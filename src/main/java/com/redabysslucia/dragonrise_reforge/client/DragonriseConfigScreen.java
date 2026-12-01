package com.redabysslucia.dragonrise_reforge.client;

import com.redabysslucia.dragonrise_reforge.config.DragonriseConfig;
import com.redabysslucia.dragonrise_reforge.util.AdvancedDriving;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Dragon Rise 配置界面：两级结构。
 *
 * <ul>
 *   <li><b>客户端</b>：玩家自己选模式 —— 关闭 / 高级（手动换挡）/ 进阶（换挡更严 + 发动机磨损）；</li>
 *   <li><b>服务端</b>：管理员选择是否强制覆盖 —— 自动 / 强制高级 / 强制进阶 / 强制关闭。</li>
 * </ul>
 *
 * <p>Forge 1.20.1 不会自动生成配置 GUI，必须注册 {@code ConfigScreenHandler.ConfigScreenFactory}。
 *
 * <p>服务端页在联机时只能看（serverconfig 归服务端），单机存档由本地管理员身份写入
 * {@code serverconfig/dragonrise_reforge-server.toml}。
 */
@OnlyIn(Dist.CLIENT)
public class DragonriseConfigScreen extends Screen {

    /** 当前页 */
    private enum Tab {
        CLIENT("客户端"),
        SERVER("服务端");

        final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    private final Screen parent;
    private Tab tab = Tab.CLIENT;

    public DragonriseConfigScreen(Screen parent) {
        super(Component.literal("Dragon Rise 配置"));
        this.parent = parent;
    }

    // ------------------------------------------------------------------ 布局

    @Override
    protected void init() {
        int cx = this.width / 2;
        int tabY = this.height / 4 - 10;

        addRenderableWidget(Button.builder(tabLabel(Tab.CLIENT), b -> switchTab(Tab.CLIENT))
                .bounds(cx - 154, tabY, 150, 20).build());
        addRenderableWidget(Button.builder(tabLabel(Tab.SERVER), b -> switchTab(Tab.SERVER))
                .bounds(cx + 4, tabY, 150, 20).build());

        int y = tabY + 30;
        if (tab == Tab.CLIENT) {
            buildClientPage(cx, y);
        } else {
            buildServerPage(cx, y);
        }

        addRenderableWidget(Button.builder(Component.literal("完成"), b -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(this.parent);
            }
        }).bounds(cx - 100, this.height - 40, 200, 20).build());
    }

    private void buildClientPage(int cx, int y) {
        Button mode = Button.builder(Component.literal(clientModeLabel()), b -> {
            if (AdvancedDriving.forcedByServer()) {
                return;
            }
            cycleClientMode();
            b.setMessage(Component.literal(clientModeLabel()));
        }).bounds(cx - 150, y, 300, 20).build();
        mode.active = !AdvancedDriving.forcedByServer();
        addRenderableWidget(mode);
    }

    private void buildServerPage(int cx, int y) {
        Button policy = Button.builder(Component.literal(serverPolicyLabel()), b -> {
            if (!canEditServer()) {
                return;
            }
            cycleServerPolicy();
            b.setMessage(Component.literal(serverPolicyLabel()));
        }).bounds(cx - 150, y, 300, 20).build();
        policy.active = canEditServer();
        addRenderableWidget(policy);
    }

    private void switchTab(Tab next) {
        this.tab = next;
        this.rebuildWidgets();
    }

    private Component tabLabel(Tab which) {
        return Component.literal((tab == which ? "-> " : "   ") + which.label);
    }

    // ------------------------------------------------------------------ 客户端模式

    /** 0 = 关闭，1 = 高级，2 = 进阶 */
    private int clientMode() {
        try {
            if (!DragonriseConfig.CLIENT.advancedDriving.get()) {
                return 0;
            }
            return DragonriseConfig.CLIENT.hardcoreDriving.get() ? 2 : 1;
        } catch (Exception ignored) {
            return 0;
        }
    }

    private void cycleClientMode() {
        int next = (clientMode() + 1) % 3;
        try {
            DragonriseConfig.CLIENT.advancedDriving.set(next >= 1);
            DragonriseConfig.CLIENT.hardcoreDriving.set(next == 2);
            DragonriseConfig.CLIENT_SPEC.save();
        } catch (Exception ignored) {
            // 配置还没加载时忽略
        }
    }

    private String clientModeLabel() {
        String state;
        int mode = clientMode();
        if (mode == 2) {
            state = "进阶（手动换挡 + 发动机磨损）";
        } else if (mode == 1) {
            state = "高级（手动换挡）";
        } else {
            state = "关闭（自动挡）";
        }
        String hint = AdvancedDriving.forcedByServer() ? "  [服务器已强制]" : "  (点击切换)";
        return "驾驶模式：" + state + hint;
    }

    // ------------------------------------------------------------------ 服务端策略

    private DragonriseConfig.AdvancedModePolicy policy() {
        try {
            return DragonriseConfig.SERVER.advancedModePolicy.get();
        } catch (Exception ignored) {
            return DragonriseConfig.AdvancedModePolicy.AUTO;
        }
    }

    private void cycleServerPolicy() {
        DragonriseConfig.AdvancedModePolicy[] all = DragonriseConfig.AdvancedModePolicy.values();
        int next = (policy().ordinal() + 1) % all.length;
        try {
            DragonriseConfig.SERVER.advancedModePolicy.set(all[next]);
            DragonriseConfig.SERVER_SPEC.save();
        } catch (Exception ignored) {
            // 联机时服务端配置只读
        }
    }

    /** 单机存档（本地即管理员）才能改服务端策略。 */
    private boolean canEditServer() {
        return this.minecraft != null && this.minecraft.hasSingleplayerServer();
    }

    private String serverPolicyLabel() {
        String state;
        switch (policy()) {
            case FORCE_ON -> state = "强制高级（覆盖玩家设置）";
            case FORCE_HARDCORE -> state = "强制进阶（覆盖玩家设置）";
            case FORCE_OFF -> state = "强制关闭（覆盖玩家设置）";
            default -> state = "自动（听玩家自己的客户端设置）";
        }
        String hint = canEditServer() ? "  (点击切换)" : "  [联机时由服务器管理员在 serverconfig 设置]";
        return "服务端策略：" + state + hint;
    }

    // ------------------------------------------------------------------ 绘制

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);
        int cx = this.width / 2;
        int y = this.height / 4;
        gui.drawCenteredString(this.font, this.title, cx, y - 40, 0xFFFFFF);

        if (tab == Tab.CLIENT) {
            gui.drawCenteredString(this.font,
                    Component.literal("Shift 升档 / Ctrl 降档；开启后覆盖原版 Ctrl 加力与 sbw_addition 慢速"),
                    cx, y + 26, 0xA0A0A0);
            gui.drawCenteredString(this.font,
                    Component.literal("当前生效：" + (AdvancedDriving.isActive() ? "是" : "否")),
                    cx, y + 42, 0xC0C0C0);
        } else {
            gui.drawCenteredString(this.font,
                    Component.literal("服务端策略优先级最高，会覆盖所有玩家的客户端选择"),
                    cx, y + 26, 0xA0A0A0);
            gui.drawCenteredString(this.font,
                    Component.literal("文件：serverconfig/dragonrise_reforge-server.toml"),
                    cx, y + 42, 0x808080);
        }

        super.render(gui, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}
