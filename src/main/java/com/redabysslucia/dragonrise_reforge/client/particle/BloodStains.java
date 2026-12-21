package com.redabysslucia.dragonrise_reforge.client.particle;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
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
    private final Map<BlockPos, Patch> patches = new LinkedHashMap<>();
    private int count;

    public record Pixel(double x0, double z0, double x1, double z1, double y, int color, int born) {}

    public static final class Patch {
        public final BlockPos pos;
        private final BlockState support;
        private final List<AABB> boxes;
        private final BitSet occupied = new BitSet(256);
        public final List<Pixel> pixels = new ArrayList<>();

        Patch(Level level, BlockPos pos) {
            this.pos = pos;
            support = level.getBlockState(pos);
            boxes = support.getCollisionShape(level, pos).toAabbs();
        }

        public boolean visible(Level level) {
            return level.hasChunkAt(pos) && level.getBlockState(pos) == support;
        }

        private boolean add(int x, int z, double surface, int color, int born) {
            int index = (z & 15) * 16 + (x & 15);
            if (occupied.get(index)) return false;
            double left = (x & 15) / 16.0, front = (z & 15) / 16.0;
            for (var box : boxes) {
                if (Math.abs(pos.getY() + box.maxY - surface) > 0.002) continue;
                double x0 = Math.max(left, box.minX), x1 = Math.min(left + 1.0 / 16, box.maxX);
                double z0 = Math.max(front, box.minZ), z1 = Math.min(front + 1.0 / 16, box.maxZ);
                if (x0 >= x1 || z0 >= z1) continue;
                pixels.add(new Pixel(pos.getX() + x0, pos.getZ() + z0, pos.getX() + x1, pos.getZ() + z1,
                        pos.getY() + box.maxY + 0.002, color, born));
                occupied.set(index);
                return true;
            }
            return false;
        }
    }

    public Collection<Patch> patches() { return patches.values(); }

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
                Patch patch = patches.computeIfAbsent(pos, key -> new Patch(level, key));
                int color = edge > 0.85 ? 0x64111c : random.nextInt(5) == 0 ? 0x9f2027 : 0x81131d;
                if (patch.add(x, z, contact.y, color, age + (int) (distance * 1.35)) && ++count >= MAX_PIXELS) return;
            }
        }
        patches.values().removeIf(p -> p.pixels.isEmpty());
    }
}
