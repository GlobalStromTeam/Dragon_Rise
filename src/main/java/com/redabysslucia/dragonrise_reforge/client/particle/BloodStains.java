package com.redabysslucia.dragonrise_reforge.client.particle;

import com.redabysslucia.dragonrise_reforge.entities.TerroristEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small, temporary surface decals. Pixels are clipped to the supporting block, never placed into the world. */
public final class BloodStains {
    private static final int MAX_PIXELS = 240;
    private static final int LIMB_BUDGET = 1280;
    private final Map<BlockPos, Patch> patches = new LinkedHashMap<>();
    final boolean limbPools;
    private int count, poolPixels;

    public BloodStains() { this(false); }

    private BloodStains(boolean limbPools) { this.limbPools = limbPools; }

    public static BloodStains forDeath(PathfinderMob mob, FragmentMotion.Injury injury) {
        return new BloodStains(mob instanceof TerroristEntity
                && (injury.isolated() || injury == FragmentMotion.Injury.SHATTER));
    }

    public record Pixel(double x0, double z0, double x1, double z1, double y, int color, int born) {}

    public static final class Patch {
        public final BlockPos pos;
        private final BlockState support;
        private final List<AABB> boxes, overhead;
        private final BitSet occupied = new BitSet(256);
        public final List<Pixel> pixels = new ArrayList<>();

        Patch(Level level, BlockPos pos, boolean checkAbove) {
            this.pos = pos;
            support = level.getBlockState(pos);
            boxes = support.getCollisionShape(level, pos).toAabbs();
            var above = pos.above();
            overhead = checkAbove ? level.getBlockState(above).getCollisionShape(level, above).toAabbs() : List.of();
        }

        public boolean visible(Level level) {
            return level.hasChunkAt(pos) && level.getBlockState(pos) == support;
        }

        // The base box of stairs can extend under a higher tread. Do not flood through that hidden face.
        private boolean exposed(int x, int z, double surface) {
            double px = ((x & 15) + .5) / 16, pz = ((z & 15) + .5) / 16, y = surface - pos.getY();
            if (y >= .999) for (var box : overhead) if (box.contains(px, .001, pz)) return false;
            boolean top = false;
            for (var box : boxes) {
                if (box.contains(px, y + .001, pz)) return false;
                if (Math.abs(box.maxY - y) <= .002 && box.contains(px, y - .001, pz)) top = true;
            }
            return top;
        }

        // Already painted floor remains traversable to another pool on this same surface.
        private Mark add(int x, int z, double surface, int color, int born) {
            int index = (z & 15) * 16 + (x & 15);
            double left = (x & 15) / 16.0, front = (z & 15) / 16.0;
            for (var box : boxes) {
                if (Math.abs(pos.getY() + box.maxY - surface) > 0.002) continue;
                double x0 = Math.max(left, box.minX), x1 = Math.min(left + 1.0 / 16, box.maxX);
                double z0 = Math.max(front, box.minZ), z1 = Math.min(front + 1.0 / 16, box.maxZ);
                if (x0 >= x1 || z0 >= z1) continue;
                if (occupied.get(index)) return Mark.COVERED;
                pixels.add(new Pixel(pos.getX() + x0, pos.getZ() + z0, pos.getX() + x1, pos.getZ() + z1,
                        pos.getY() + box.maxY + 0.002, color, born));
                occupied.set(index);
                return Mark.NEW;
            }
            return Mark.UNSUPPORTED;
        }
    }

    private enum Mark { UNSUPPORTED, COVERED, NEW }

    public Collection<Patch> patches() { return patches.values(); }

    /** A single spreading pool under the landed head. Grow only through adjoining support pixels. */
    public void pool(Level level, Vec3 contact, int age, boolean large) {
        if (count != 0 || poolPixels != 0) return;
        spread(level, contact, age, large ? 12.2 : 6.8);
    }

    private Patch surface(Level level, int x, int below, int z, double y) {
        var pos = new BlockPos(x >> 4, below, z >> 4);
        Patch patch = patches.get(pos);
        if (patch == null) {
            if (!level.hasChunkAt(pos) || !level.getFluidState(pos).isEmpty()
                    || !level.getFluidState(pos.above()).isEmpty()) return null;
            patch = new Patch(level, pos, limbPools);
            patches.put(pos, patch);
        }
        return !limbPools || patch.exposed(x, z, y) ? patch : null;
    }

    void limbPool(Level level, Vec3 contact, Vec3 center, int age, FragmentMotion.Part part, int length) {
        if (poolPixels >= LIMB_BUDGET) return;
        double radius = switch (part) {
            case CORPSE -> 8.6;
            case BODY -> 7.4;
            default -> length <= 3 ? 5.1 : length <= 7 ? 5.7 : 6.2;
        };
        // A tip can hang over a ledge. Search back along the landed piece, never down to a different floor.
        int below = Mth.floor(contact.y - .001);
        int steps = Mth.ceil(16 * contact.subtract(center).horizontalDistance());
        for (int i = 0; i <= steps; i++) {
            Vec3 anchor = i == 0 ? contact : contact.lerp(center, (double)i/steps);
            int x = Mth.floor(anchor.x * 16), z = Mth.floor(anchor.z * 16);
            if (surface(level, x, below, z, contact.y) == null) continue;
            spread(level, new Vec3(anchor.x, contact.y, anchor.z), age, radius);
            return;
        }
        patches.values().removeIf(p -> p.pixels.isEmpty());
    }

    private void spread(Level level, Vec3 contact, int age, double radius) {
        int cx = Mth.floor(contact.x * 16), cz = Mth.floor(contact.z * 16);
        int below = Mth.floor(contact.y - .001);
        var random = RandomSource.create(Mth.getSeed(cx, below, cz));
        double tilt = random.nextDouble() * .7 - .35;
        // One bounded flood fill on landing, never a per-frame scan of the terrain.
        int mid = Mth.ceil(radius * 1.2), width = mid*2 + 1;
        int[] queue = new int[width*width];
        int[] steps = {-1, 1, -width, width};
        BitSet seen = new BitSet(queue.length);
        queue[0] = mid*width + mid;
        seen.set(queue[0]);
        for (int read = 0, end = 1; read < end; read++) {
            int index = queue[read], dx = index % width - mid, dz = index / width - mid;
            if (Math.abs(dx) == mid || Math.abs(dz) == mid) continue;
            double distance = Math.sqrt(dx*dx + dz*dz*1.48 + tilt*dx*dz);
            double edge = distance / radius;
            // Short, uneven lobes break the outline without isolated droplets.
            double rim = 1 + .065 * Math.sin(dx*.73 + dz*.19) + .05 * Math.cos(dz*.85 - dx*.38);
            if (edge > rim - .055 + .11 * random.nextFloat()) continue;
            int x = cx + dx, z = cz + dz;
            Patch patch = surface(level, x, below, z, contact.y);
            if (patch == null) continue;
            int color = edge > rim - .13 ? 0x61101c : edge < .42 ? 0x701121
                    : random.nextInt(7) == 0 ? 0x9f2027 : 0x81131d;
            Mark mark = patch.add(x, z, contact.y, color, age + (int)(distance*1.6));
            if (mark == Mark.UNSUPPORTED) continue;
            if (mark == Mark.NEW && ++poolPixels >= LIMB_BUDGET) break;
            for (int step : steps) {
                int next = index + step;
                if (seen.get(next)) continue;
                seen.set(next);
                queue[end++] = next;
            }
        }
        patches.values().removeIf(p -> p.pixels.isEmpty());
    }

    public void splash(Level level, Vec3 contact, FragmentMotion.Part part, int age) {
        if (count >= MAX_PIXELS) return;
        double radius = switch (part) {
            case CORPSE -> 5.6;
            case BODY -> 4.1;
            case BLOOD -> 0.65;
            case BONE -> 0;
            case HEAD -> 1.65;
            default -> 2.15;
        };
        if (radius == 0) return;
        int cx = Mth.floor(contact.x * 16), cz = Mth.floor(contact.z * 16);
        int below = Mth.floor(contact.y - 0.001);
        var random = RandomSource.create(Mth.getSeed(cx, below, cz) ^ part.ordinal());
        int reach = Mth.ceil(radius + 1);
        for (int dz = -reach; dz <= reach; dz++) {
            for (int dx = -reach; dx <= reach; dx++) {
                double distance = Math.sqrt(dx * dx + dz * dz * 1.27);
                double edge = distance / radius;
                if (edge > 0.79 + random.nextFloat() * 0.39 && (edge > 1.6 || random.nextFloat() > 0.11)) continue;
                int x = cx + dx, z = cz + dz;
                var pos = new BlockPos(x >> 4, below, z >> 4);
                if (!level.hasChunkAt(pos) || !level.getFluidState(pos).isEmpty() || !level.getFluidState(pos.above()).isEmpty())
                    continue;
                Patch patch = patches.computeIfAbsent(pos, key -> new Patch(level, key, limbPools));
                int color = edge > 0.85 ? 0x64111c : random.nextInt(5) == 0 ? 0x9f2027 : 0x81131d;
                if (patch.add(x, z, contact.y, color, age + (int) (distance * 1.35)) == Mark.NEW && ++count >= MAX_PIXELS) return;
            }
        }
        patches.values().removeIf(p -> p.pixels.isEmpty());
    }
}
