package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.ShootParameters;
import com.atsuishio.superbwarfare.entity.projectile.CannonShellEntity;
import com.atsuishio.superbwarfare.entity.projectile.FastThrowableProjectile;
import com.atsuishio.superbwarfare.entity.projectile.MediumRocketEntity;
import com.atsuishio.superbwarfare.entity.projectile.MortarShellEntity;
import com.atsuishio.superbwarfare.init.ModEntities;
import com.atsuishio.superbwarfare.world.saveddata.ProjectileChunkSavedData;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class ShellFlightGameTests {
    // The GameTest runner can place this fixture within a single chunk of the loaded edge.
    // Prepare a 64-block firing lane for the tests that require a complete first step.
    private static Vec3 range(GameTestHelper test) {
        var pos = test.absolutePos(new BlockPos(8, 2, 8));
        for (int i = 0; i <= 4; i++) test.getLevel().getChunk((pos.getX() >> 4) + i, pos.getZ() >> 4);
        return new Vec3(pos.getX() + .5, 290.5, pos.getZ() + .5);
    }

    private static long[] requests(GameTestHelper test) {
        return ProjectileChunkSavedData.get(test.getLevel()).save(new CompoundTag()).getLongArray("LoadedChunks");
    }

    @GameTest(template = "dr_sbw_floor", batch = "shell_flight", setupTicks = 10)
    public static void missesAndImpact(GameTestHelper test) {
        var level = test.getLevel();
        var player = test.makeMockPlayer();
        var start = range(test);
        var before = requests(test);
        var motion = new Vec3(2048, 0, 0);
        double t = LoadedFlight.projectileLimit(level, start, motion);
        test.assertTrue(t > 0 && t < 1, "Need unloaded border");
        int border = (int)Math.round(start.x + motion.x * t) >> 4;
        int z = BlockPos.containing(start).getZ() >> 4;
        for (int i = 0; i < 32; i++) {
            var shot = ModEntities.CANNON_SHELL.get().create(level);
            shot.setOwner(i % 2 == 0 ? player : null);
            shot.setPos(start);
            shot.setDeltaMovement(motion);
            shot.tickCount = 5;
            test.assertTrue(level.addFreshEntity(shot), "Could not add shell");
            shot.tick();
            test.assertTrue(shot.isRemoved() && !shot.getExploded() && shot.getX() < border * 16
                    && shot.getX() > border * 16 - .1, "Miss " + i + " from " + start + " to " + shot.position() + " border=" + border * 16 + " exploded=" + shot.getExploded());
        }
        // From here a normal step is safe but any unbounded eight-step probe reaches new terrain.
        var cluster = ModEntities.CANNON_SHELL.get().create(level);
        var wp = ModEntities.MORTAR_SHELL.get().create(level);
        var rocket = ModEntities.MEDIUM_ROCKET.get().create(level);
        cluster.setType(CannonShellEntity.Type.CM);
        wp.setType(MortarShellEntity.Type.WP);
        rocket.setType(MediumRocketEntity.Type.CM);
        for (var shot : new FastThrowableProjectile[]{cluster, wp, rocket}) {
            try {
                shot.setPos(border * 16 - 24.5, start.y, start.z);
                shot.shoot(1, 0, 0, 10, 0);
                shot.tickCount = 5;
                shot.tick();
                test.assertTrue(!shot.isRemoved() && level.getChunkSource().getChunkNow(border, z) == null,
                        "Fuze probed unloaded terrain " + shot);
            } finally {
                shot.discard();
            }
        }
        var wall = BlockPos.containing(start).east(3);
        var old = level.getBlockState(wall);
        var hit = ModEntities.CANNON_SHELL.get().create(level);
        try {
            level.setBlockAndUpdate(wall, Blocks.BEDROCK.defaultBlockState());
            hit.setType(CannonShellEntity.Type.HE);
            hit.setPos(start);
            hit.setDeltaMovement(motion);
            hit.tickCount = 5;
            hit.tick();
            test.assertTrue(hit.getExploded(), "Lost hit on loaded part of clipped segment");
        } finally {
            level.setBlockAndUpdate(wall, old);
            hit.discard();
        }
        test.assertTrue(level.getChunkSource().getChunkNow(border, z) == null, "Loaded terrain past border");
        test.assertTrue(Arrays.equals(before, requests(test)), "Ordnance queued SBW chunks");
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "vehicle_shell", setupTicks = 10)
    public static void vehicleRound(GameTestHelper test) {
        var level = test.getLevel();
        var tank = com.redabysslucia.dragonrise_reforge.init.ModEntities.ZTZ99A.get().create(level);
        var carrier = com.redabysslucia.dragonrise_reforge.init.ModEntities.M106.get().create(level);
        var start = range(test);
        try {
            for (var vehicle : new com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity[]{tank, carrier}) {
                var gun = vehicle.getGunData(vehicle == tank ? "Cannon" : "Main");
                var params = new ShootParameters(vehicle, test.makeMockPlayer(), level, start,
                        new Vec3(1, 0, 0), gun, 0, false, null, null);
                test.assertTrue(gun.item.shootBullet(params), "Could not fire " + vehicle);
                var rounds = level.getEntitiesOfClass(FastThrowableProjectile.class,
                        new net.minecraft.world.phys.AABB(start, start).inflate(2));
                test.assertTrue(rounds.size() == 1, "Expected a single vehicle shot " + rounds);
                var shot = rounds.get(0);
                try {
                    test.assertTrue(shot.getLife() == (vehicle == tank ? 400 : 1200),
                            "SBW launch lifetime " + shot.getLife());
                    var motion = shot.getDeltaMovement();
                    shot.tick();
                    test.assertTrue(shot.getLife() == (vehicle == tank ? 40 : 240) && !shot.isRemoved(),
                            "Post-launch " + shot + " lifetime=" + shot.getLife() + " initial=" + motion + " velocity=" + shot.getVelocity() + " power=" + params.power);
                } finally {
                    shot.discard();
                }
            }
            test.succeed();
        } finally {
            tank.discard();
            carrier.discard();
        }
    }

    @GameTest(template = "dr_sbw_floor", batch = "shell_profiles", setupTicks = 10)
    public static void ordnanceProfiles(GameTestHelper test) {
        var level = test.getLevel();
        var start = range(test);
        var before = requests(test);
        var cannon = ModEntities.CANNON_SHELL.get().create(level);
        var mortar = ModEntities.MORTAR_SHELL.get().create(level);
        var rocket = ModEntities.MEDIUM_ROCKET.get().create(level);
        var light = ModEntities.SMALL_CANNON_SHELL.get().create(level);
        var aa = com.redabysslucia.dragonrise_reforge.init.ModEntities.AASHELL.get().create(level);
        var artillery = ModEntities.CANNON_SHELL.get().create(level);
        var missile = ModEntities.WIRE_GUIDE_MISSILE.get().create(level);
        FastThrowableProjectile[] rounds = {cannon, mortar, rocket, light, aa, artillery, missile};
        try {
            artillery.setLife(800);
            mortar.setLife(1200);
            rocket.setLife(80);
            light.setLife(20);
            missile.setLife(3600);
            for (var shot : rounds) {
                shot.setPos(start);
                shot.setDeltaMovement(shot == cannon ? 58.3333 : 3, 0, 0);
                shot.tickCount = 1;
                shot.tick();
                test.assertTrue(!shot.isRemoved(), "Premature removal " + shot);
                if (shot != missile) test.assertTrue(Arrays.equals(before, requests(test)), "Unexpected tickets " + shot);
            }
            test.assertTrue(cannon.getLife() == 40 && mortar.getLife() == 240 && rocket.getLife() == 80
                    && light.getLife() == 20 && artillery.getLife() == 800 && aa.getLife() == 160, "Wrong ordnance lifetime");
            test.assertTrue(missile.getLife() == 3600 && Arrays.stream(requests(test))
                    .anyMatch(k -> k == missile.chunkPosition().toLong()), "Missile lost flight time or tickets");
            cannon.setSyncedTick(39);
            cannon.setDeltaMovement(0, 0, 0);
            cannon.tick();
            test.assertTrue(cannon.isRemoved() && !cannon.getExploded(), "Safety timeout left shell or detonated");
            // Includes the pending-entity phase and the default 20-tick active TTL.
            test.runAfterDelay(45, () -> {
                test.assertTrue(Arrays.stream(requests(test)).noneMatch(k -> k == missile.chunkPosition().toLong()),
                        "Expired missile request remained in SavedData");
                test.succeed();
            });
        } finally {
            for (var shot : rounds) shot.discard();
        }
    }
}
