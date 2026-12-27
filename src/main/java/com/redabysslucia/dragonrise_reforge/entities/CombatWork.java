package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Server-thread scratch space. Never share a sight decision, path or firing clearance. */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class CombatWork {
    private static final Map<Level, CombatWork> ACTIVE = new IdentityHashMap<>();
    private final Long2ObjectOpenHashMap<List<LivingEntity>> contacts = new Long2ObjectOpenHashMap<>();
    private final Long2ByteOpenHashMap flat = new Long2ByteOpenHashMap();
    final Long2IntOpenHashMap tankHeights = new Long2IntOpenHashMap();
    private int paths = 16, coverPlans = 5, routes = 3;
    private int dispersals = 4, shelterSearches = 1;

    private CombatWork() {}

    static CombatWork of(Level level) {
        return ACTIVE.computeIfAbsent(level, ignored -> new CombatWork());
    }

    @SubscribeEvent public static void end(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.level.isClientSide) ACTIVE.remove(event.level);
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level level && !level.isClientSide) ACTIVE.remove(level);
    }

    boolean path() { return paths-- > 0; }
    boolean coverPlan() { return coverPlans-- > 0; }
    boolean route() { return routes-- > 0; }
    boolean disperse() { return dispersals-- > 0; }
    boolean shelterSearch() { return shelterSearches-- > 0; }

    // Cache raid contacts separately so ordinary patrols don't scan all the villagers.
    // One broad phase per 64-block cell and sensor range. Each observer still checks
    // range, faction, vehicle, field of view and its own line of sight.
    List<LivingEntity> nearby(Entity origin, int radius, boolean raid, boolean expanded) {
        BlockPos p = origin.blockPosition();
        int x = p.getX() >> 6, y = p.getY() >> 6, z = p.getZ() >> 6;
        long key = BlockPos.asLong(x, 8*y + (expanded ? 4 : 0) + (radius == CombatSenses.TANK_SIGHT ? 2 : 0) + (raid ? 1 : 0), z);
        var found = contacts.get(key);
        if (found == null) {
            var cell = new AABB(x*64, y*64, z*64, x*64+64, y*64+64, z*64+64);
            found = origin.level().getEntitiesOfClass(LivingEntity.class, cell.inflate(radius + 6),
                    target -> target instanceof ArmedNpc || target instanceof Player || target instanceof CivilianEntity
                            || expanded && (target instanceof Enemy || target.getTeam() != null)
                            || raid && (target instanceof Villager || target instanceof IronGolem));
            if (found.size() >= 12) contacts.put(key, found);
        }
        return found;
    }

    // If the entire search disc plus the cover rays lies on one level, exposed
    // surface, no low ray can hit cover. Holes, roofs and uneven ground fall back
    // to the full search. Store only this tick's result for each shared 8x8 tile.
    boolean openGround(Level level, BlockPos p) {
        int y = p.getY();
        for (int x = (p.getX()-12) >> 3; x <= (p.getX()+12) >> 3; x++) {
            for (int z = (p.getZ()-12) >> 3; z <= (p.getZ()+12) >> 3; z++) {
                long key = BlockPos.asLong(x, y, z);
                byte result = flat.get(key);
                if (result == 0) {
                    result = (byte)(flatTile(level, x*8, y, z*8) ? 1 : -1);
                    flat.put(key, result);
                }
                if (result < 0) return false;
            }
        }
        return true;
    }

    private static boolean flatTile(Level level, int x, int y, int z) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null) return false;
        var cursor = new BlockPos.MutableBlockPos();
        for (int i=x; i<x+8; i++) for (int j=z; j<z+8; j++) {
            if (chunk.getHeight(Heightmap.Types.WORLD_SURFACE, i & 15, j & 15) != y-1) return false;
            cursor.set(i, y-1, j);
            if (!chunk.getBlockState(cursor).isFaceSturdy(level, cursor, Direction.UP)) return false;
        }
        return true;
    }
}
