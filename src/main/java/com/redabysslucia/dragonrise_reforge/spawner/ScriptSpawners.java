package com.redabysslucia.dragonrise_reforge.spawner;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/** Server-thread scripting API. Events are scoped to a level and never load remote chunks. */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class ScriptSpawners {
    static final String EMIT = "dr_emit.";
    private static final Map<ServerLevel, Map<ResourceLocation, Set<BlockPos>>> INDEX = new IdentityHashMap<>();
    private record Pending(long due, ResourceLocation event) {}
    private static final Map<ServerLevel, Deque<Pending>> AFTER_BLAST = new IdentityHashMap<>();
    private ScriptSpawners() {}

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            INDEX.remove(level);
            AFTER_BLAST.remove(level);
        }
    }

    @SubscribeEvent public static void afterBlast(TickEvent.LevelTickEvent tick) {
        if (tick.phase != TickEvent.Phase.END || !(tick.level instanceof ServerLevel level)) return;
        var queue = AFTER_BLAST.get(level);
        if (queue == null) return;
        while (!queue.isEmpty() && queue.peekFirst().due <= level.getGameTime())
            emit(level, queue.removeFirst().event);
        if (queue.isEmpty()) AFTER_BLAST.remove(level);
    }

    static void listen(ServerLevel level, BlockPos pos, ResourceLocation event, boolean add) {
        if (event == null) return;
        if (add) {
            INDEX.computeIfAbsent(level, k -> new HashMap<>())
                    .computeIfAbsent(event, k -> new LinkedHashSet<>()).add(pos.immutable());
        } else {
            var events = INDEX.get(level);
            if (events == null) return;
            var targets = events.get(event);
            if (targets != null && targets.remove(pos) && targets.isEmpty()) events.remove(event);
            if (events.isEmpty()) INDEX.remove(level);
        }
    }

    public static int trigger(ServerLevel level, BlockPos pos) {
        if (!level.getServer().isSameThread() || !level.hasChunkAt(pos)) return 0;
        if (level.getBlockEntity(pos) instanceof ScriptSpawnerBlockEntity spawner)
            return spawner.fire(level, ScriptSpawnerEvent.Cause.DIRECT);
        return 0;
    }

    public static int emit(ServerLevel level, ResourceLocation event) {
        if (!level.getServer().isSameThread()) return 0;
        var events = INDEX.get(level);
        if (events == null || !events.containsKey(event)) return 0;
        int count = 0;
        // A function may remove a block or edit a listener while dispatching this event.
        for (BlockPos pos : List.copyOf(events.get(event))) {
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof ScriptSpawnerBlockEntity spawner
                    && event.equals(spawner.event())) count += spawner.fire(level, ScriptSpawnerEvent.Cause.EVENT);
        }
        return count;
    }

    public static void onDeath(Entity entity) {
        if (!(entity.level() instanceof ServerLevel level) || !INDEX.containsKey(level)) return;
        for (String tag : List.copyOf(entity.getTags())) {
            if (!tag.startsWith(EMIT)) continue;
            var event = ResourceLocation.tryParse(tag.substring(EMIT.length()));
            if (event == null || !INDEX.getOrDefault(level, Map.of()).containsKey(event)) continue;
            // SBW queues hull explosions for the next server tick. Avoid spawning into that blast.
            if (entity instanceof VehicleEntity)
                AFTER_BLAST.computeIfAbsent(level, k -> new ArrayDeque<>()).addLast(new Pending(level.getGameTime() + 2, event));
            else emit(level, event);
        }
    }
}
