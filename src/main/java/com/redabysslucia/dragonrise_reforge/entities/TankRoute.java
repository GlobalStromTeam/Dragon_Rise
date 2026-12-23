package com.redabysslucia.dragonrise_reforge.entities;


import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/** A short, rolling A* search over loaded terrain. Each node is a possible hull centre. */
final class TankRoute {
    static final int HORIZON = 24;
    private static final int BLOCKED = Integer.MIN_VALUE, STEP = 2;
    private final Level level;
    private final Long2IntOpenHashMap columns;
    private final List<AABB> vehicles;
    private final List<TankTraffic.Lane> lanes;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    TankRoute(Level level, List<AABB> vehicles) {
        this.level = level;
        this.columns = new Long2IntOpenHashMap();
        this.vehicles = vehicles;
        this.lanes = List.of();
    }

    TankRoute(PatrolTankEntity tank, int radius, List<TankTraffic.Lane> lanes) {
        this.level = tank.level();
        // Terrain can be reused for this tick. Occupied space and firing lanes remain live.
        this.columns = CombatWork.of(level).tankHeights;
        this.lanes = lanes;
        this.vehicles = level.getEntitiesOfClass(VehicleEntity.class,
                tank.getBoundingBox().inflate(radius, 4, radius), v -> v != tank && v.isAlive()).stream()
                .map(v -> v.getBoundingBox().inflate(2.3, 1, 2.3)).toList();
    }

    private record Node(BlockPos pos, double cost, double remaining, Node previous) {
        double score() { return cost + remaining; }
    }

    /** Return the furthest straight leg of the best local route, or null if boxed in. */
    Vec3 waypoint(Vec3 start, Vec3 goal) {
        return waypoint(start, goal, false);
    }

    boolean reaches(Vec3 start, Vec3 goal) {
        return goal.subtract(start).horizontalDistanceSqr() <= HORIZON * HORIZON
                && waypoint(start, goal, true) != null;
    }

    private Vec3 waypoint(Vec3 start, Vec3 goal, boolean requireArrival) {
        Vec3 direction = goal.subtract(start).multiply(1, 0, 1);
        double distance = direction.length();
        Vec3 end = start.add(direction.normalize().scale(Math.min(HORIZON, distance)));
        if (straight(start, end)) return end;

        BlockPos origin = BlockPos.containing(start.x, Math.round(start.y), start.z);
        var open = new PriorityQueue<Node>(Comparator.comparingDouble(Node::score));
        Map<BlockPos, Node> visited = new HashMap<>();
        Node best = new Node(origin, 0, horizontal(origin, end), null);
        visited.put(origin, best);
        open.add(best);
        for (int budget = 160; !open.isEmpty() && budget > 0; budget--) {
            Node node = open.remove();
            BlockPos p = node.pos;
            if (visited.get(p) != node) continue;
            if (node.remaining < best.remaining) best = node;
            if (best.remaining <= 1.5) break;
            for (int dx = -STEP; dx <= STEP; dx += STEP) {
                for (int dz = -STEP; dz <= STEP; dz += STEP) {
                    if (dx == 0 && dz == 0) continue;
                    int x = p.getX() + dx, z = p.getZ() + dz;
                    if (Math.abs(x - origin.getX()) > HORIZON || Math.abs(z - origin.getZ()) > HORIZON) continue;
                    int y = footprint(x, p.getY(), z);
                    if (y == BLOCKED) continue;
                    var next = new BlockPos(x, y, z);
                    double cost = node.cost + Math.hypot(dx, dz) + 2 * Math.abs(y - p.getY());
                    Node seen = visited.get(next);
                    if (seen != null && cost >= seen.cost) continue;
                    if (dx != 0 && dz != 0 && (footprint(x, p.getY(), p.getZ()) == BLOCKED
                            || footprint(p.getX(), p.getY(), z) == BLOCKED)) continue;
                    Node child = new Node(next, cost, horizontal(next, end), node);
                    visited.put(next, child);
                    open.add(child);
                }
            }
        }
        if (requireArrival && (best.remaining > 1.5 || !straight(Vec3.atBottomCenterOf(best.pos), goal))) return null;
        for (Node step = best; step.previous != null; step = step.previous) {
            Vec3 point = Vec3.atBottomCenterOf(step.pos);
            if (straight(start, point)) return point;
        }
        return null;
    }

    private static double horizontal(BlockPos p, Vec3 end) {
        return Math.hypot(p.getX() + .5 - end.x, p.getZ() + .5 - end.z);
    }

    boolean straight(Vec3 start, Vec3 end) {
        int steps = Mth.ceil(end.subtract(start).horizontalDistance());
        int y = (int)Math.round(start.y);
        for (int i = 1; i <= steps; i++) {
            Vec3 sample = start.lerp(end, (double)i / steps);
            y = footprint(Mth.floor(sample.x), y, Mth.floor(sample.z));
            if (y == BLOCKED) return false;
        }
        return true;
    }

    // Extend the five-wide driving envelope one block at each end for the parked hull.
    Vec3 parkingSpot(int x, int y, int z, boolean alongZ) {
        int floor = footprint(x, y, z);
        if (floor == BLOCKED) return null;
        int dx = alongZ ? 0 : 1, dz = 1 - dx;
        if (footprint(x+dx, floor, z+dz) == BLOCKED || footprint(x-dx, floor, z-dz) == BLOCKED) return null;
        return new Vec3(x + .5, floor, z + .5);
    }

    // Check the full width, not just a centre ray. Reject cliffs, deep water and low roofs.
    private int footprint(int x, int y, int z) {
        for (AABB hull : vehicles) if (hull.contains(x + .5, y, z + .5)) return BLOCKED;
        for (var lane : lanes) if (lane.contains(x + .5, y, z + .5)) return BLOCKED;
        int center = surface(x, y, z);
        if (center == BLOCKED) return BLOCKED;
        int low = center, high = center;
        for (int i = -2; i <= 2; i++) {
            for (int j = -2; j <= 2; j++) {
                int ground = surface(x + i, center, z + j);
                if (ground == BLOCKED) return BLOCKED;
                low = Math.min(low, ground);
                high = Math.max(high, ground);
                if (high - low > 1) return BLOCKED;
            }
        }
        return center;
    }

    private int surface(int x, int y, int z) {
        long key = BlockPos.asLong(x, y, z);
        int known = columns.getOrDefault(key, Integer.MAX_VALUE);
        if (known != Integer.MAX_VALUE) return known;
        int height = findSurface(x, y, z);
        columns.put(key, height);
        return height;
    }

    private int findSurface(int x, int y, int z) {
        var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null) return BLOCKED;
        for (int h = y + 3; h >= y - 2; h--) {
            var block = chunk.getBlockState(cursor.set(x, h, z));
            if (!block.getFluidState().isEmpty()) return BLOCKED;
            if (block.getCollisionShape(level, cursor).isEmpty()) continue;
            return h <= y ? h + 1 : BLOCKED;
        }
        return BLOCKED;
    }
}
