package com.redabysslucia.dragonrise_reforge.client.particle;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Fixed 20 Hz motion. No renderer or entity state is retained, so the solver can be tested on a server. */
public final class FragmentMotion {
    public enum Part {
        HEAD(0, 28, 8, 8, 8), BODY(0, 18, 8, 12, 4),
        RIGHT_ARM(-6, 18, 4, 12, 4), LEFT_ARM(6, 18, 4, 12, 4),
        RIGHT_LEG(-1.9, 6, 4, 12, 4), LEFT_LEG(1.9, 6, 4, 12, 4),
        CORPSE(0, 12, 16, 24, 4),
        HEART(-1, 19, 2, 3, 2), LIVER(1.5, 17, 4, 2, 3), INTESTINES(0, 15, 5, 3, 3),
        BLOOD(0, 19, 1, 1, 1), BONE(0, 19, 1, 2, 1);

        final double x, y;
        final int width, height, depth;

        Part(double x, double y, int width, int height, int depth) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.depth = depth;
        }

        public boolean chip() { return this == BLOOD || this == BONE; }
        public boolean organ() { return this == HEART || this == LIVER || this == INTESTINES; }
    }

    /** Cut distances are measured in skin pixels down from the shoulder or hip. */
    public enum Injury {
        SHATTER(null, 0), HEADSHOT(null, 0), INTACT(null, 0),
        LEFT_HAND(Part.LEFT_ARM, 9), RIGHT_HAND(Part.RIGHT_ARM, 9),
        LEFT_FOOT(Part.LEFT_LEG, 9), RIGHT_FOOT(Part.RIGHT_LEG, 9),
        LEFT_FOREARM(Part.LEFT_ARM, 6), RIGHT_FOREARM(Part.RIGHT_ARM, 6),
        LEFT_SHIN(Part.LEFT_LEG, 6), RIGHT_SHIN(Part.RIGHT_LEG, 6),
        HEADSHOT_POOL(null, 0), HEADSHOT_REAR(null, 0);

        private static final Injury[] SINGLE = {LEFT_HAND, RIGHT_HAND, LEFT_FOOT, RIGHT_FOOT,
                LEFT_FOREARM, RIGHT_FOREARM, LEFT_SHIN, RIGHT_SHIN};
        public final Part limb;
        public final int cut;

        Injury(Part limb, int cut) {
            this.limb = limb;
            this.cut = cut;
        }

        public boolean isolated() { return limb != null; }
        public boolean wholeBody() { return this == INTACT || this == HEADSHOT_POOL || this == HEADSHOT_REAR; }

        public static Injury single(long seed, boolean critical) {
            // A weapon critical always severs a hand or foot at the wrist or ankle.
            return SINGLE[Math.floorMod(Long.hashCode(seed), critical ? 4 : SINGLE.length)];
        }
    }

    /** Pixel bounds within the original skin box, measured from its upper front corner. */
    public record Slice(int x, int y, int z, int w, int h, int d) {
        static Slice whole(Part part) {
            return new Slice(0, 0, 0, part.width, part.height, part.depth);
        }
    }

    public static final int LIFETIME = 400;
    private static final float FLAT = (float) (Math.PI / 2);
    public final Part part;
    public final Slice slice;
    public final Injury injury;
    public final int lifetime, color;
    public final float scale;
    public final Quaternionf previousRotation = new Quaternionf(), rotation = new Quaternionf();
    public Vec3 previous, position;
    private Vec3 velocity;
    private final Vector3f spin;
    private final double hx, hy, hz;
    private Quaternionf rest;
    private int grounded;
    private boolean stained;
    private double halfHeight;
    private final float yaw;
    private float fallSign, pitch, previousPitch, angularSpeed;

    public static List<FragmentMotion> burst(Vec3 origin, float yaw, Vector3f impulse, long seed,
                                             int blood, int bone, Injury injury) {
        var random = RandomSource.create(seed);
        List<FragmentMotion> pieces = new ArrayList<>(10 + blood + bone);
        Vec3 source = origin;
        if (injury != Injury.SHATTER) {
            pieces.add(new FragmentMotion(Part.CORPSE, Slice.whole(Part.CORPSE), origin, yaw, impulse, random, injury));
        }
        if (injury.wholeBody()) return pieces;
        if (injury.isolated()) {
            Part limb = injury.limb;
            var end = new Slice(0, injury.cut, 0, limb.width, limb.height - injury.cut, limb.depth);
            pieces.add(new FragmentMotion(limb, end, origin, yaw, impulse, random));
            source = origin.add(new Vec3(limb.x, limb.y + 6 - injury.cut - Part.BLOOD.y, 0)
                    .scale(1.0 / 16).yRot(-(float) Math.toRadians(yaw)));
        } else if (injury == Injury.HEADSHOT) {
            source = origin.add(0, (Part.HEAD.y - Part.BLOOD.y) / 16, 0);
            for (int i = 0; i < 8; i++) {
                var octant = new Slice((i & 1) * 4, (i & 2) * 2, i & 4, 4, 4, 4);
                pieces.add(new FragmentMotion(Part.HEAD, octant, origin, yaw, impulse, random));
            }
        } else {
            boolean splitTorso = random.nextInt(3) != 0;
            for (Part part : List.of(Part.HEAD, Part.BODY, Part.RIGHT_ARM, Part.LEFT_ARM, Part.RIGHT_LEG, Part.LEFT_LEG)) {
                if (part == Part.BODY ? splitTorso : part != Part.HEAD && random.nextBoolean()) {
                    int cut = part == Part.BODY ? 6 + random.nextInt(2) : 5 + random.nextInt(3);
                    var top = new Slice(0, 0, 0, part.width, cut, part.depth);
                    var bottom = new Slice(0, cut, 0, part.width, part.height - cut, part.depth);
                    pieces.add(new FragmentMotion(part, top, origin, yaw, impulse, random));
                    pieces.add(new FragmentMotion(part, bottom, origin, yaw, impulse, random));
                } else {
                    pieces.add(new FragmentMotion(part, Slice.whole(part), origin, yaw, impulse, random));
                }
            }
            if (splitTorso) {
                for (Part part : List.of(Part.HEART, Part.LIVER, Part.INTESTINES))
                    pieces.add(new FragmentMotion(part, Slice.whole(part), origin, yaw, impulse, random));
            }
        }
        for (int i = 0; i < blood + bone; i++) {
            Part part = i < blood ? Part.BLOOD : Part.BONE;
            pieces.add(new FragmentMotion(part, Slice.whole(part), source, yaw, impulse, random));
        }
        return pieces;
    }

    private FragmentMotion(Part part, Slice slice, Vec3 origin, float yawDegrees, Vector3f impulse, RandomSource random) {
        this(part, slice, origin, yawDegrees, impulse, random, Injury.SHATTER);
    }

    private FragmentMotion(Part part, Slice slice, Vec3 origin, float yawDegrees, Vector3f impulse,
                           RandomSource random, Injury injury) {
        this.part = part;
        this.slice = slice;
        this.injury = injury;
        yaw = -(float) Math.toRadians(yawDegrees);
        rotation.rotationY(yaw);
        previousRotation.set(rotation);
        boolean chip = part.chip();
        scale = chip ? 0.52f + random.nextFloat() * 0.94f : 1;
        lifetime = chip ? 36 + random.nextInt(23) : LIFETIME;
        color = switch (part) {
            case BLOOD -> random.nextBoolean() ? 0x9d2020 : 0x64131b;
            case BONE -> random.nextBoolean() ? 0xe4cbaf : 0xb88e72;
            default -> 0xffffff;
        };
        double dx = slice.x + (slice.w - part.width) * 0.5;
        double dy = (part.height - slice.h) * 0.5 - slice.y;
        double dz = (part.depth - slice.d) * 0.5 - slice.z;
        double headOffset = injury.isolated() || injury.wholeBody() ? 4 : 0;
        position = previous = origin.add(new Vec3(part.x + dx, part.y + dy + headOffset, dz).scale(1.0 / 16).yRot(yaw));
        double extra = chip || part.organ() ? 0 : part == Part.HEAD ? 0.5 : 0.25;
        hx = (slice.w * 0.5 + extra) / 16;
        hy = (slice.h * 0.5 + (part == Part.CORPSE ? headOffset : extra)) / 16;
        hz = (slice.d * 0.5 + extra) / 16;
        halfHeight = hy * scale;
        if (part == Part.CORPSE) {
            double forward = impulse.x * Math.sin(yaw) + impulse.z * Math.cos(yaw);
            fallSign = Math.abs(forward) < 0.018 ? (random.nextBoolean() ? 1 : -1) : Math.signum((float) forward);
            // Keep the rear detail visible when there is room. The normal wall check can reverse the fall.
            if (injury == Injury.HEADSHOT_REAR) fallSign = 1;
            angularSpeed = 0.024f + Math.min(0.054f, (float) Math.abs(forward) * 0.3f);
            velocity = Vec3.ZERO;
            spin = new Vector3f();
            return;
        }
        double speed = chip ? 0.34 : part == Part.BODY ? 0.085 : part.organ() ? 0.105 : 0.145;
        double side = Math.signum(part.x) * speed * 0.8 + dx * 0.056;
        if (part == Part.BODY) side += dy * 0.024;
        Vec3 toss = new Vec3(side + signed(random) * speed * 0.65,
                chip ? random.nextDouble() * 0.47 - 0.13 : random.nextDouble() * 0.14 + dy * 0.026 + (part == Part.HEAD ? 0.12 : 0),
                signed(random) * speed + dz * 0.056).yRot(yaw);
        velocity = toss.add(impulse.x, impulse.y, impulse.z);
        spin = new Vector3f(signed(random), signed(random), signed(random)).mul(chip ? 0.66f : 0.32f);
    }

    private static float signed(RandomSource random) { return random.nextFloat() * 2 - 1; }

    public float fallProgress(float partialTick) {
        return (previousPitch + partialTick * (pitch - previousPitch)) / FLAT;
    }

    public float fallDirection() { return fallSign; }

    // Rotate about the feet, accelerating under gravity. Choose the clearer side before committing.
    private void fall(Level level) {
        Vec3 forward = new Vec3(0, 0, fallSign).yRot(yaw);
        if (pitch == 0 && !roomToFall(level, forward) && roomToFall(level, forward.reverse())) {
            fallSign = -fallSign;
            forward = forward.reverse();
        }
        angularSpeed += 0.012f + 0.049f * (float) Math.sin(pitch);
        pitch = Math.min(FLAT, pitch + angularSpeed);
        rotation.rotationY(yaw).rotateX(fallSign * pitch);
        double reach = hy * (Math.sin(pitch) - Math.sin(previousPitch));
        Matrix3f m = new Matrix3f().set(rotation);
        double x = extent(m.m00, m.m10, m.m20), y = extent(m.m01, m.m11, m.m21), z = extent(m.m02, m.m12, m.m22);
        double floor = position.y - halfHeight;
        var box = new AABB(position.x - x, floor, position.z - z, position.x + x, floor + 2 * y, position.z + z);
        double vy = velocity.y - 0.072;
        var moved = Entity.collideBoundingBox(null, new Vec3(forward.x * reach, vy, forward.z * reach), box, level, List.of());
        position = box.getCenter().add(moved);
        halfHeight = y;
        boolean landed = moved.y > vy + 1e-6;
        velocity = new Vec3(0, landed ? 0 : vy * 0.98, 0);
        grounded = landed && pitch == FLAT ? grounded + 1 : 0;
    }

    private boolean roomToFall(Level level, Vec3 forward) {
        Vec3 center = position.add(forward.scale(hy)).add(0, hz - halfHeight, 0);
        double x = Math.abs(forward.x) * hy + Math.abs(forward.z) * hx;
        double z = Math.abs(forward.z) * hy + Math.abs(forward.x) * hx;
        return level.noCollision(new AABB(center.x - x, center.y - hz + 0.001, center.z - z,
                center.x + x, center.y + hz, center.z + z));
    }

    public void step(Level level) {
        previous = position;
        previousRotation.set(rotation);
        previousPitch = pitch;
        if (grounded >= 12 && level.getGameTime() % 10 != 0) return;

        if (part == Part.CORPSE) {
            fall(level);
            return;
        }

        if (rest == null) rotation.rotateXYZ(spin.x, spin.y, spin.z).normalize();
        else rotation.slerp(rest, grounded >= 10 ? 1f : 0.36f);

        // Project the rotated box onto the world axes. Keep the old sole on the floor while rolling.
        Matrix3f m = new Matrix3f().set(rotation);
        double x = extent(m.m00, m.m10, m.m20), y = extent(m.m01, m.m11, m.m21), z = extent(m.m02, m.m12, m.m22);
        double floor = position.y - halfHeight;
        AABB box = new AABB(position.x - x, floor, position.z - z, position.x + x, floor + 2 * y, position.z + z);
        double vy = velocity.y - (part.chip() ? 0.058 : 0.072);
        Vec3 requested = new Vec3(velocity.x, vy + (grounded > 0 ? 0 : halfHeight - y), velocity.z);
        Vec3 moved = Entity.collideBoundingBox(null, requested, box, level, List.of());
        position = box.getCenter().add(moved);
        halfHeight = y;
        double vx = moved.x == requested.x ? velocity.x : -velocity.x * 0.32;
        double vz = moved.z == requested.z ? velocity.z : -velocity.z * 0.32;
        if (moved.y > requested.y + 1e-6) {
            boolean bounce = vy < -0.19 && rest == null && part != Part.BLOOD;
            if (bounce) {
                vy = -vy * 0.31;
                spin.mul(0.60f);
            } else {
                if (rest == null) rest = restingRotation();
                grounded++;
                vy = 0;
            }
            double drag = bounce ? 0.73 : part == Part.BLOOD ? 0 : 0.58;
            vx *= drag;
            vz *= drag;
        } else {
            if (moved.y < requested.y) vy = -Math.abs(vy) * 0.18;
            grounded = 0;
            rest = null;
        }
        velocity = new Vec3(vx * 0.98, vy * 0.98, vz * 0.98);
    }

    public void leaveStain(Level level, BloodStains stains, int age) {
        if (stained || grounded == 0 || part == Part.BONE || injury == Injury.INTACT) return;
        boolean pool = stains.limbPools && (injury.isolated() || part == Part.BODY
                || part == Part.LEFT_ARM || part == Part.RIGHT_ARM || part == Part.LEFT_LEG || part == Part.RIGHT_LEG);
        // A free fragment may slide and roll after its first bounce. Wait for the final resting rotation.
        if (pool && part != Part.CORPSE && grounded < 11) return;
        stained = true;
        Vector3f offset = new Vector3f();
        if (injury.isolated()) {
            // Use the landed joint transform so the stain follows the stump as the arm swings out.
            var limb = FractureMesh.of(this).stream().filter(s -> s.part() == injury.limb).findFirst().orElseThrow();
            offset.set((float) injury.limb.x, (float) (16 - injury.limb.y - 6 + injury.cut), 0);
            limb.joint(1, fallSign).transform(offset.sub(limb.pivot()));
            rotation.transform(offset.add(limb.pivot()).mul(1, -1, -1).div(16));
        } else if (pool) {
            // Local +Y is the upper end. For an upper slice use the lower cut, for a lower slice the upper cut.
            // A whole torso has multiple open joints, so keep its pool centred underneath it.
            if (part != Part.BODY || slice.h < part.height) {
                float end = slice.y == 0 && slice.h < part.height ? -1 : 1;
                rotation.transformPositiveY(offset).mul(end * (slice.h - 1) / 32f);
            }
        } else if (part == Part.CORPSE) {
            rotation.transformPositiveY(offset).mul(0.73f);
        }
        Vec3 contact = new Vec3(position.x + offset.x, position.y - halfHeight, position.z + offset.z);
        if (pool) stains.limbPool(level, contact, position, age, part, slice.h);
        else if (injury == Injury.HEADSHOT_POOL || injury == Injury.HEADSHOT_REAR)
            stains.pool(level, contact, age, injury == Injury.HEADSHOT_POOL);
        else stains.splash(level, contact, injury.isolated() ? Part.BODY : part, age);
    }

    private double extent(float a, float b, float c) {
        return (Math.abs(a) * hx + Math.abs(b) * hy + Math.abs(c) * hz) * scale;
    }

    private Quaternionf restingRotation() {
        // Put the nearest broad face on the floor. Arms and legs must not balance on their ends.
        Vector3f normal = rotation.transformPositiveZ(new Vector3f());
        if (normal.y < 0) normal.negate();
        return new Quaternionf().rotationTo(normal, new Vector3f(0, 1, 0)).mul(rotation).normalize();
    }
}
