package com.redabysslucia.dragonrise_reforge.api.marker;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class TaskScope extends Item {
    static final int LIMIT = 32;
    static final int NAME_LENGTH = 24;
    static final int[] COLORS = {0x24DEFF, 0xFFFFFF, 0xFF4141};
    static final String[] NAMES = {"青蓝", "白色", "红色"};

    @Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private static final ResourceLocation ID = new ResourceLocation(Dragonrise_reforge.MODID, "task_scope");

        @SubscribeEvent
        public static void register(RegisterEvent event) {
            event.register(ForgeRegistries.Keys.ITEMS, ID, TaskScope::new);
        }

        @SubscribeEvent
        public static void addOperatorItem(BuildCreativeModeTabContentsEvent event) {
            if (!event.getTabKey().equals(CreativeModeTabs.OP_BLOCKS) || !event.hasPermissions()) return;
            var stack = new ItemStack(ForgeRegistries.ITEMS.getValue(ID));
            if (!event.getEntries().contains(stack)) event.accept(stack);
        }
    }

    private TaskScope() {
        super(new Properties().stacksTo(1));
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("任务标记望远镜");
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.literal("主手右键标点 · 对准自己的标记右键编辑、左键删除")
                .withStyle(ChatFormatting.AQUA));
    }

    static boolean held(Player player) {
        return player != null && player.getMainHandItem().getItem() instanceof TaskScope;
    }

    // Server thread only. Each viewer receives just the changes to their permitted set.
    private record Pin(UUID owner, ResourceLocation dimension, MarkerPacket.Point point) {}
    private static final Map<UUID, Pin> pins = new LinkedHashMap<>();
    private static final Map<UUID, Map<UUID, Pin>> sent = new HashMap<>();

    static void act(ServerPlayer author, ScopeAction action) {
        if (!held(author) || author.isSpectator() || !author.isAlive()
                || !author.level().dimension().location().equals(action.dimension())) return;
        UUID owner = author.getUUID();
        if (action.kind() == ScopeAction.Kind.PLACE) {
            if (author.getCooldowns().isOnCooldown(author.getMainHandItem().getItem())) return;
            author.getCooldowns().addCooldown(author.getMainHandItem().getItem(), 4);
            if (pins.values().stream().filter(p -> p.owner.equals(owner)).count() >= LIMIT) {
                author.displayClientMessage(Component.literal("已达 32 个标记，请先删除旧标记"), true);
                return;
            }

            // The projectile helper for view vectors reports entity feet. Use the actual ray intersection.
            var eye = author.getEyePosition();
            var block = author.pick(256, 1, false);
            var end = block.getLocation();
            var bounds = author.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1);
            var entity = ProjectileUtil.getEntityHitResult(author, eye, end, bounds,
                    e -> e.isPickable() && !e.isSpectator() && !e.isPassengerOfSameVehicle(author),
                    eye.distanceToSqr(end));
            HitResult hit = entity == null ? block : entity;
            if (hit.getType() == HitResult.Type.MISS) {
                author.displayClientMessage(Component.literal("请对准 256 格内的方块或实体"), true);
                return;
            }
            var pos = hit.getLocation();
            pins.put(UUID.randomUUID(), new Pin(owner, action.dimension(),
                    new MarkerPacket.Point(pos.x, pos.y, pos.z, COLORS[0], author.getScoreboardName())));
            return;
        }
        Pin pin = pins.get(action.id());
        if (pin == null || !pin.owner.equals(owner) || !pin.dimension.equals(action.dimension())) return;
        if (action.kind() == ScopeAction.Kind.DELETE) {
            pins.remove(action.id());
        } else if (action.color() >= 0 && action.color() < COLORS.length) {
            var p = pin.point;
            var name = net.minecraft.SharedConstants.filterText(action.label()).strip();
            pins.put(action.id(), new Pin(owner, pin.dimension,
                    new MarkerPacket.Point(p.x(), p.y(), p.z(), COLORS[action.color()], name)));
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || (pins.isEmpty() && sent.isEmpty())) return;
        var players = event.getServer().getPlayerList();
        for (var viewer : players.getPlayers()) {
            var dimension = viewer.level().dimension().location();
            var previous = sent.getOrDefault(viewer.getUUID(), Map.of());
            if (!held(viewer) && previous.isEmpty()) continue;
            Map<UUID, Pin> next = new HashMap<>();
            if (held(viewer)) {
                pins.forEach((id, pin) -> {
                    var author = players.getPlayer(pin.owner);
                    // Vanilla scoreboard teams are canonical objects. null == null is intentional.
                    if (author == null || !pin.dimension.equals(dimension) || viewer.getTeam() != author.getTeam()) return;
                    next.put(id, pin);
                    if (!pin.equals(previous.get(id))) {
                        new MarkerPacket(dimension, id.toString(), pin.point, pin.owner).send(viewer);
                    }
                });
            }
            for (UUID id : previous.keySet()) {
                if (!next.containsKey(id)) new MarkerPacket(dimension, id.toString(), null, previous.get(id).owner).send(viewer);
            }
            if (next.isEmpty()) sent.remove(viewer.getUUID());
            else sent.put(viewer.getUUID(), next);
        }
    }

    private static void leave(Player player) {
        if (!(player instanceof ServerPlayer)) return;
        sent.remove(player.getUUID());
        pins.values().removeIf(pin -> pin.owner.equals(player.getUUID()));
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        leave(event.getEntity());
    }

    @SubscribeEvent
    public static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        leave(event.getEntity());
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        pins.clear();
        sent.clear();
    }
}
