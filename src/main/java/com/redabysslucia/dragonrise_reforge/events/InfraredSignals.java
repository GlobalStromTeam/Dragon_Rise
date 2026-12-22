package com.redabysslucia.dragonrise_reforge.events;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.special.InfraredStrobeEntity;
import com.redabysslucia.dragonrise_reforge.item.InfraredItem;
import com.redabysslucia.dragonrise_reforge.network.ModNetwork;
import com.redabysslucia.dragonrise_reforge.network.message.InfraredSyncMessage;
import com.redabysslucia.dragonrise_reforge.network.message.InfraredSyncMessage.Beam;
import com.redabysslucia.dragonrise_reforge.network.message.InfraredSyncMessage.Flash;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 远距同步只传光源，不扩大实体追踪范围，也不保活区块。只在服务端主线程访问。 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class InfraredSignals {
    private static final Map<ServerLevel, InfraredSignals> LEVELS = new IdentityHashMap<>();
    private final Map<UUID, Flash> flashes = new HashMap<>();
    private final Map<UUID, InfraredSyncMessage> previous = new HashMap<>();

    private InfraredSignals() {}

    public static void update(InfraredStrobeEntity strobe, long started) {
        if (!(strobe.level() instanceof ServerLevel level)) return;
        var state = LEVELS.computeIfAbsent(level, ignored -> new InfraredSignals());
        state.flashes.put(strobe.getUUID(), new Flash(strobe.getId(),
                strobe.position().add(0, InfraredStrobeEntity.LENS_HEIGHT, 0), started));
    }

    @SubscribeEvent
    public static void onRemove(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof InfraredStrobeEntity strobe)) return;
        // 卸载区块时只保留最后位置和起始时间。被清除或摧毁的弹体要立即撤销信号。
        var state = LEVELS.get(level);
        var reason = strobe.getRemovalReason();
        if (state != null && reason != null && reason.shouldDestroy()) state.flashes.remove(strobe.getUUID());
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) LEVELS.remove(level);
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        if (now % 4 != 0) return;
        var state = LEVELS.computeIfAbsent(level, ignored -> new InfraredSignals());
        state.flashes.values().removeIf(f -> now - f.started() >= InfraredStrobeEntity.DURATION);
        state.previous.keySet().removeIf(id -> level.getPlayerByUUID(id) == null);
        List<Beam> beams = new ArrayList<>();
        if (level.players().size() > 1) {
            for (ServerPlayer player : level.players()) {
                if (!player.isAlive() || player.isSpectator()) continue;
                collect(level, player, InteractionHand.MAIN_HAND, beams);
                collect(level, player, InteractionHand.OFF_HAND, beams);
            }
        }
        if (beams.isEmpty() && state.flashes.isEmpty() && state.previous.isEmpty()) return;
        for (ServerPlayer viewer : level.players()) state.send(level, viewer, beams, now);
    }

    private void send(ServerLevel level, ServerPlayer viewer, List<Beam> beams, long now) {
        Vec3 eye = viewer.getCamera().getEyePosition();
        double range = InfraredSyncMessage.RANGE * InfraredSyncMessage.RANGE;
        var visible = flashes.values().stream().filter(f -> eye.distanceToSqr(f.position()) <= range).toList();
        var remote = beams.stream().filter(b -> b.playerId() != viewer.getId() && eye.distanceToSqr(b.start()) <= range).toList();
        var message = new InfraredSyncMessage(level.dimension().location(), visible, remote);
        if (visible.isEmpty() && remote.isEmpty()) {
            if (previous.remove(viewer.getUUID()) == null) return;
        } else {
            // 静止时每秒一次心跳即可。闪烁相位由接收方按世界时间算，无需逐帧广播。
            var last = previous.put(viewer.getUUID(), message);
            if (now % 20 != 0 && message.equals(last)) return;
        }
        ModNetwork.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(() -> viewer), message);
    }

    private static void collect(ServerLevel level, ServerPlayer player, InteractionHand hand, List<Beam> beams) {
        var stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof InfraredItem device) || !InfraredItem.enabled(stack)) return;
        Vec3 eye = player.getEyePosition();
        Vec3 start = InfraredItem.emitter(player, hand, 1);
        if (clipLoaded(level, player, eye, start) != null) return;
        Vec3 end = eye.add(player.getViewVector(1).scale(device.range()));
        var aim = clipLoaded(level, player, eye, end);
        if (aim != null) end = aim.getLocation();
        var obstruction = clipLoaded(level, player, start, end);
        if (obstruction != null) end = obstruction.getLocation();
        if (start.distanceToSqr(end) > 0.0001) {
            beams.add(new Beam(player.getId(), start, end, device.mode() == InfraredItem.Mode.ILLUMINATOR,
                    aim != null || obstruction != null));
        }
    }

    // 不能让 256 格的长射线触发服务端同步加载或生成区块。
    private static BlockHitResult clipLoaded(ServerLevel level, ServerPlayer player, Vec3 start, Vec3 end) {
        var context = new ClipContext(start, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player);
        return BlockGetter.traverseBlocks(start, end, context, (ctx, pos) -> {
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) return null;
            var state = chunk.getBlockState(pos);
            if (state.isAir()) return null;
            return ctx.getBlockShape(state, chunk, pos).clip(start, end, pos);
        }, ctx -> null);
    }
}
