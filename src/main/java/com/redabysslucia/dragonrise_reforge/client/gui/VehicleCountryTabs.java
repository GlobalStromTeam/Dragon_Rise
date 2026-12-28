package com.redabysslucia.dragonrise_reforge.client.gui;

import com.atsuishio.superbwarfare.data.vehicle.DefaultVehicleData;
import com.atsuishio.superbwarfare.data.vehicle.VehicleData;
import com.atsuishio.superbwarfare.item.container.ContainerBlockItem;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModTabs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;

import javax.annotation.Nullable;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * 创意物品栏左侧的国家筛选侧栏。
 *
 * <p>现代与二战页各自保存筛选状态，物品页不显示侧栏。
 * 过滤物品列表的入口是 {@link #applyFilter}，它由
 * {@code CreativeInventoryScreenSideTabsMixin} 在 selectTab / refreshSearchResults
 * / refreshCurrentTabContents 之后调用。</p>
 *
 * <p>国家归属不额外维护表：载具物品是 ContainerBlockItem，NBT 里带
 * {@code BlockEntityTag.EntityType}，用它查 Superb Warfare 的
 * {@code DefaultVehicleData#getContainerIcon()}，图标路径形如
 * {@code textures/gui/vehicle/type/cn_land.png}，前缀就是国家码。
 * 拿不到数据时回退去读模组自带的 {@code data/<ns>/sbw/vehicles/<id>.json}。</p>
 */
public final class VehicleCountryTabs {

    public static final int TAB_W = 32;
    // 六个按钮在 136 像素高的创造栏内排成一列，底图的每帧仍为 32 × 26。
    public static final int TAB_H = 22;
    private static final int FRAME_H = 26;
    /** 国别图标使用 16 × 10 的居中显示框。 */
    public static final int ICON_W = 16;
    public static final int ICON_H = 10;
    public static final int ICON_X = (TAB_W - ICON_W) / 2;
    public static final int ICON_Y = (TAB_H - ICON_H) / 2;
    /** 第一枚侧栏顶端相对面板顶部的下移量，避开顶部的原版 tab 条 */
    public static final int TOP_INSET = 4;
    /** 侧栏整体右移，让 tab 压住面板左边缘 4px（和原版上挂 tab 压面板一个道理） */
    public static final int RIGHT_SHIFT = 4;

    private static final ResourceLocation FRAME =
            new ResourceLocation("dragonrise_reforge", "textures/gui/tab/side_tabs.png");

    // 复用创造栏 tab_icon 的方形底图，保留星徽两侧的字母和上下透明留白。
    private static final Country ALL = new Country("all",
            new ResourceLocation(Dragonrise_reforge.MODID, "textures/item/tab_icon.png"), 64, 64, Set.of());
    private static final VehicleCountryTabs MODERN = new VehicleCountryTabs(List.of(
            ALL,
            new Country("cn", 128, 80, "cn", "kp", "red"),
            // 侧栏分组与车上的国旗独立。以色列、南美、日韩沿用美国页。
            new Country("us", 128, 80, "us", "jp", "kr", "il", "blue",
                    "ar", "bo", "br", "cl", "co", "ec", "gy", "py", "pe", "sr", "uy", "ve"),
            new Country("ru", 128, 80, "ru", "ussr", "kp", "red"),
            new Country("eu", 128, 80, "gm", "de", "dr", "fr", "uk", "se", "ukr", "nl", "eu"),
            new Country("misc", 16, 16, "defense", "civilian", "land", "aircraft", "water",
                    "helicopter", "airship", "otto")
    ));
    private static final VehicleCountryTabs WW2 = new VehicleCountryTabs(List.of(
            ALL,
            new Country("ussr", 128, 80, "ussr"),
            new Country("de", 128, 80, "dr", "gm", "de"),
            new Country("us", tabIcon("ww2_us"), 128, 80, Set.of("us")),
            new Country("uk", 128, 80, "uk"),
            new Country("jp", 128, 80, "jp")
    ));

    private final List<Country> countries;
    private Country current = ALL;

    private VehicleCountryTabs(List<Country> countries) {
        this.countries = countries;
    }

    private static ResourceLocation tabIcon(String name) {
        return new ResourceLocation(Dragonrise_reforge.MODID, "textures/gui/tab/tab_" + name + ".png");
    }

    private record Country(String code, ResourceLocation icon, int srcW, int srcH, Set<String> nations) {
        Country(String code, int srcW, int srcH, String... nations) {
            this(code, tabIcon(code), srcW, srcH, Set.of(nations));
        }
    }

    @Nullable
    public static VehicleCountryTabs forTab(@Nullable CreativeModeTab tab) {
        if (tab == null) return null;
        if (ModTabs.MBT_TAB.isPresent() && tab == ModTabs.MBT_TAB.get()) return MODERN;
        if (ModTabs.WW2_TAB.isPresent() && tab == ModTabs.WW2_TAB.get()) return WW2;
        return null;
    }

    private Country find(String code) {
        return countries.stream().filter(c -> c.code().equals(code)).findFirst().orElse(ALL);
    }

    public void setCurrent(String code) {
        bootstrap();
        current = find(code);
        saveState();
    }

    // ------------------------------------------------- 选择状态持久化

    private static boolean bootstrapped;
    private static Path stateFile;

    /**
     * 选择状态的生命周期：本次游戏进程内一直保留（关背包、切标签页、换维度、退世界再进都不重置），
     * 只有在「退出游戏」时才清掉 —— 关闭客户端时由 JVM 关钩子删除状态文件，
     * 所以下次启动一定是「全部」。进程被强杀时钩子不会执行，文件会留下，下次启动原样恢复。
     */
    private static void bootstrap() {
        if (bootstrapped) {
            return;
        }
        bootstrapped = true;
        try {
            stateFile = FMLPaths.CONFIGDIR.get().resolve("dragonrise_reforge_tab_selection.json");
            Runtime.getRuntime().addShutdownHook(new Thread(VehicleCountryTabs::clearState, "dragonrise-tab-state"));
            if (Files.exists(stateFile)) {
                String json = Files.readString(stateFile, StandardCharsets.UTF_8);
                JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
                if (obj.has("selected")) {
                    MODERN.current = MODERN.find(obj.get("selected").getAsString());
                }
                if (obj.has("ww2")) {
                    WW2.current = WW2.find(obj.get("ww2").getAsString());
                }
            }
        } catch (Throwable ignored) {
            stateFile = null;
        }
    }

    private static void saveState() {
        bootstrap();
        if (stateFile == null) {
            return;
        }
        try {
            Files.createDirectories(stateFile.getParent());
            JsonObject obj = new JsonObject();
            obj.addProperty("selected", MODERN.current.code());
            obj.addProperty("ww2", WW2.current.code());
            Files.writeString(stateFile, obj.toString(), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            // 写不了就退化成纯内存状态
        }
    }

    private static void clearState() {
        try {
            if (stateFile != null) {
                Files.deleteIfExists(stateFile);
            }
        } catch (Throwable ignored) {
            // 忽略
        }
    }

    // -------------------------------------------------------------- 绘制/命中

    /**
     * 一列放几枚：先按面板高度算，如果排出来的列数往左放不下屏幕，
     * 再把每一列压高一点，保证不会跑到窗口外面去。
     */
    private int capacity(CreativeModeInventoryScreen screen) {
        int byHeight = Math.max(1, (screen.getYSize() - TOP_INSET) / TAB_H);
        int maxCols = Math.max(1, (screen.getGuiLeft() + RIGHT_SHIFT) / TAB_W);
        int needCols = (countries.size() + byHeight - 1) / byHeight;
        if (needCols > maxCols) {
            byHeight = (countries.size() + maxCols - 1) / maxCols;
        }
        return byHeight;
    }

    private int tabX(CreativeModeInventoryScreen screen, int index) {
        return screen.getGuiLeft() - TAB_W * (index / capacity(screen) + 1) + RIGHT_SHIFT;
    }

    private int tabY(CreativeModeInventoryScreen screen, int index) {
        return screen.getGuiTop() + TOP_INSET + (index % capacity(screen)) * TAB_H;
    }

    /**
     * 未选中的 tab：画在面板之前，多出来的 4px 会被面板左框压住，
     * 看上去就是「塞在面板下面」。
     */
    public void renderBehind(CreativeModeInventoryScreen screen, GuiGraphics gg) {
        bootstrap();
        for (int i = 0; i < countries.size(); i++) {
            if (countries.get(i) != current) {
                drawTab(screen, gg, i, false);
            }
        }
    }

    /** 选中那枚：最后画，压在面板之上；tooltip 也在这里出。 */
    public void renderSelectedOnTop(CreativeModeInventoryScreen screen, GuiGraphics gg, int mouseX, int mouseY) {
        drawTab(screen, gg, countries.indexOf(current), true);
        String hovered = hitTest(screen, mouseX, mouseY);
        if (hovered != null) {
            gg.renderTooltip(screen.getMinecraft().font,
                    Component.translatable("gui.dragonrise_reforge.tab." + hovered), mouseX, mouseY);
        }
    }

    private void drawTab(CreativeModeInventoryScreen screen, GuiGraphics gg, int index, boolean selected) {
        int x = tabX(screen, index);
        int y = tabY(screen, index);
        Country c = countries.get(index);
        gg.blit(FRAME, x, y, TAB_W, TAB_H, 0.0F, selected ? FRAME_H : 0.0F,
                TAB_W, FRAME_H, TAB_W, FRAME_H * 2);
        boolean logo = c == ALL;
        gg.blit(c.icon(), x + (logo ? (TAB_W - TAB_H) / 2 : ICON_X), y + (logo ? 0 : ICON_Y),
                logo ? TAB_H : ICON_W, logo ? TAB_H : ICON_H,
                0.0F, 0.0F, c.srcW(), c.srcH(), c.srcW(), c.srcH());
    }

    @Nullable
    public String hitTest(CreativeModeInventoryScreen screen, double mouseX, double mouseY) {
        for (int i = 0; i < countries.size(); i++) {
            int x = tabX(screen, i);
            int y = tabY(screen, i);
            if (mouseX >= x && mouseX < x + TAB_W && mouseY >= y && mouseY < y + TAB_H) {
                return countries.get(i).code();
            }
        }
        return null;
    }

    // -------------------------------------------------------------- 过滤逻辑

    /**
     * 把菜单里的物品列表按当前国家裁一遍。列表已被 {@code selectTab} /
     * {@code refreshSearchResults} 重新填满，所以这里可以放心就地裁。
     */
    public static void applyFilter(CreativeModeInventoryScreen.ItemPickerMenu menu, CreativeModeTab tab) {
        VehicleCountryTabs tabs = forTab(tab);
        if (tabs == null || menu == null) return;
        bootstrap();
        Country selected = tabs.current;
        if (selected != ALL && menu.items.removeIf(stack -> !selected.nations().contains(nationOf(stack)))) {
            menu.scrollTo(0.0F);
        }
    }

    private static String nationOf(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ContainerBlockItem)) return "";
        CompoundTag tag = BlockItem.getBlockEntityData(stack);
        if (tag == null || !tag.contains("EntityType", Tag.TAG_STRING)) return "";
        ResourceLocation icon = containerIcon(tag.getString("EntityType"));
        return icon == null ? "" : nationOf(icon.getPath());
    }

    /** 优先问 Superb Warfare 的载具数据，拿不到再回退读本模组的载具 json。 */
    @Nullable
    private static ResourceLocation containerIcon(String entityId) {
        try {
            Optional<EntityType<?>> type = EntityType.byString(entityId);
            if (type.isPresent()) {
                DefaultVehicleData data = VehicleData.getDefault(type.get());
                if (data != null) {
                    ResourceLocation icon = data.getContainerIcon();
                    if (icon != null) {
                        return icon;
                    }
                }
            }
        } catch (Throwable ignored) {
            // 数据没同步/实体未注册，走 json 回退
        }
        return readIconFromJson(entityId);
    }

    @Nullable
    private static ResourceLocation readIconFromJson(String entityId) {
        ResourceLocation id = ResourceLocation.tryParse(entityId);
        if (id == null || id.getPath().contains("..")) return null;
        String path = "sbw/vehicles/" + id.getPath() + ".json";

        // 兼容仍把 ContainerIcon 放在客户端清单中的旧资源包。
        try {
            ResourceLocation file = new ResourceLocation(id.getNamespace(), path);
            Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(file);
            if (resource.isPresent()) {
                try (BufferedReader reader = resource.get().openAsReader()) {
                    ResourceLocation icon = parseContainerIcon(reader);
                    if (icon != null) return icon;
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // 资源包损坏时仍可读取模组自带的配置。
        }

        // 0.8.10 的 ContainerIcon 只属于载具数据，客户端资源管理器不暴露 data/。
        if (!Dragonrise_reforge.MODID.equals(id.getNamespace())) return null;
        try {
            var mod = ModList.get().getModFileById(id.getNamespace());
            if (mod == null) return null;
            Path data = mod.getFile().findResource("data", id.getNamespace(), path);
            if (!Files.isRegularFile(data)) return null;
            try (BufferedReader reader = Files.newBufferedReader(data, StandardCharsets.UTF_8)) {
                return parseContainerIcon(reader);
            }
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    @Nullable
    private static ResourceLocation parseContainerIcon(BufferedReader reader) {
        var icon = JsonParser.parseReader(reader).getAsJsonObject().get("ContainerIcon");
        return icon != null && icon.isJsonPrimitive() ? ResourceLocation.tryParse(icon.getAsString()) : null;
    }

    /** {@code textures/gui/vehicle/type/cn_land.png} -> {@code cn} */
    public static String nationOf(String iconPath) {
        String file = iconPath;
        int slash = file.lastIndexOf('/');
        if (slash >= 0) {
            file = file.substring(slash + 1);
        }
        int dot = file.lastIndexOf('.');
        if (dot > 0) {
            file = file.substring(0, dot);
        }
        file = file.toLowerCase(Locale.ROOT);
        int underscore = file.indexOf('_');
        return underscore > 0 ? file.substring(0, underscore) : file;
    }
}
