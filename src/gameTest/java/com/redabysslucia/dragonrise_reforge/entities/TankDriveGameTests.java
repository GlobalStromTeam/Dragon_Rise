package com.redabysslucia.dragonrise_reforge.entities;


import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.PeacekeeperEntity.Uniform;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

import static com.redabysslucia.dragonrise_reforge.entities.TankCrewGameTests.*;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class TankDriveGameTests {
    private static void dummy(PathfinderMob enemy, Vec3 pos) {
        enemy.setNoGravity(true);
        enemy.setNoAi(true);
        enemy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        enemy.setHealth(1000);
        enemy.setPos(pos);
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_rear", timeoutTicks = 515)
    public static void rearHit(GameTestHelper test) {
        // Do not issue the spawn command before the crew can be found and
        // removed from the entity index. The turn deadline starts after load.
        var from = test.absolutePos(new BlockPos(11, 3, 4));
        AirRaidGameTests.onLoadedRange(test, from, from.offset(8, 0, 10),
                () -> {}, () -> rearHitTrial(test));
    }

    private static Runnable rearHitTrial(GameTestHelper test) {
        var tank = patrol(test, "t72b3", 14);
        var driver = (PeacekeeperEntity)tank.getNthEntity(0);
        var gunner = (PeacekeeperEntity)tank.getNthEntity(1);
        class Trial { int ticks; TerroristEntity enemy; double initial; }
        var trial = new Trial();
        return () -> {
            if (++trial.ticks < 25) return;
            if (trial.ticks == 25) {
                var enemy = trial.enemy = test.spawn(ModEntities.TERRORIST.get(), 19, 2, 4);
                dummy(enemy, tank.position().add(8, .5, -10));
                trial.initial = Math.abs(TankNavigator.error(tank, enemy.position()));
                test.assertTrue(trial.initial > 115 && !CombatSenses.inView(tank, enemy.position()),
                        "Test target outside blind sector");
                tank.hurt(enemy.damageSources().mobAttack(enemy), 2);
                test.assertTrue(driver.getTarget() == enemy && gunner.getTarget() == enemy,
                        "Rear impact did not alert both seats");
                return;
            }
            double error = Math.abs(TankNavigator.error(tank, trial.enemy.position()));
            if (error > 15 && trial.ticks < 213) return;
            try {
                test.assertTrue(error <= 15, "No hull alignment " + trial.initial + " -> " + error + " yaw="
                        + tank.getYRot() + " keys=" + tank.leftInputDown() + "/" + tank.rightInputDown()
                        + " driver=" + driver.getTarget() + " position=" + tank.position());
                test.succeed();
            } finally {
                trial.enemy.discard();
                remove(tank);
            }
        };
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_alert")
    public static void lockDiscipline(GameTestHelper test) {
        var tank = patrol(test, "t55a", 13);
        var driver = (TerroristEntity)tank.getNthEntity(0);
        var ally = test.spawn(ModEntities.TERRORIST.get(), 4, 3, 5);
        var enemy = test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.FRANCE).get(), 11, 3, 3);
        var closer = test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.ITALY).get(), 11, 3, 19);
        var senses = driver.combat().senses;
        try {
            tank.onHurt(1, ally, true);
            test.assertTrue(senses.attackPoint() == null, "Friendly hit acquired");
            tank.onHurt(1, enemy, false);
            test.assertTrue(senses.attackPoint() == null, "Fire damage renewed old target");
            tank.onHurt(1, enemy, true);
            senses.tick();
            test.assertTrue(driver.getTarget() == enemy && senses.locked(tank, enemy), "Closer contact stole lock");
            Vec3 known = senses.attackPoint();
            for (int x = 6; x <= 16; x++) for (int y = 1; y <= 8; y++) test.setBlock(x, y, 8, Blocks.OBSIDIAN);
            enemy.setPos(enemy.position().add(2, 0, 0));
            senses.tick();
            test.assertTrue(driver.getTarget() == null && known.equals(senses.attackPoint()), "Tracked through wall");
            driver.tickCount += 201;
            senses.tick();
            test.assertTrue(senses.attackPoint() == null && driver.getTarget() == closer, "Lock failed to expire");
            test.succeed();
        } finally {
            enemy.discard();
            closer.discard();
            ally.discard();
            remove(tank);
        }
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_route")
    public static void detour(GameTestHelper test) {
        for (int x = 1; x <= 20; x++) for (int z = 1; z <= 20; z++) test.setBlock(x, 1, z, Blocks.STONE);
        Vec3 start = Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(11, 2, 4)));
        Vec3 end = start.add(0, 0, 14);
        var parked = new AABB(start.add(-2, -1, 5), start.add(2, 3, 10));
        Vec3 around = new TankRoute(test.getLevel(), List.of(parked)).waypoint(start, end);
        test.assertTrue(around != null && Math.abs(around.x - start.x) >= 2, "Drove through parked vehicle");
        for (int x = 9; x <= 13; x++) for (int y = 2; y <= 5; y++) test.setBlock(x, y, 11, Blocks.OBSIDIAN);
        Vec3 leg = new TankRoute(test.getLevel(), List.of()).waypoint(start, end);
        test.assertTrue(leg != null && Math.abs(leg.x - start.x) >= 4, "No detour " + leg);
        for (int x = 1; x <= 20; x++) if (x < 10 || x > 12)
            for (int y = 2; y <= 5; y++) test.setBlock(x, y, 8, Blocks.OBSIDIAN);
        test.assertTrue(!new TankRoute(test.getLevel(), List.of()).straight(start, start.add(0, 0, 5)),
                "Entered gap narrower than tracks");
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_advance", timeoutTicks = 245)
    public static void movingFire(GameTestHelper test) {
        // Raise the short driving lane above the test barrier for a long line of sight.
        for (int x = 4; x <= 18; x++) for (int z = 1; z <= 20; z++) test.setBlock(x, 216, z, Blocks.STONE);
        var level = test.getLevel();
        var chunks = new ArrayList<ChunkPos>();
        for (int z = 5; z <= 53; z += 16) {
            var pos = new ChunkPos(test.absolutePos(new BlockPos(11, 216, z)));
            if (level.setChunkForced(pos.x, pos.z, true)) chunks.add(pos);
            level.getChunk(pos.x, pos.z);
        }
        var tank = patrol(test, "t55a", new BlockPos(11, 219, 5));
        class Trial { int ticks, rounds; Vec3 start; PeacekeeperEntity enemy; boolean movingShot, acquired, throttle; }
        var trial = new Trial();
        test.onEachTick(() -> {
            if (++trial.ticks < 36) return;
            int rounds = tank.getAmmoCount("MachineGun");
            if (trial.ticks == 36) {
                trial.start = tank.position();
                trial.rounds = rounds;
                trial.enemy = test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.CHINA).get(), 11, 218, 19);
                dummy(trial.enemy, trial.start.add(0, .6, 48));
                return;
            }
            double travel = tank.getZ() - trial.start.z;
            trial.acquired |= ((PathfinderMob)tank.getNthEntity(0)).getTarget() == trial.enemy;
            trial.throttle |= tank.forwardInputDown();
            trial.movingShot |= rounds < trial.rounds && tank.getDeltaMovement().horizontalDistance() > .025;
            trial.rounds = rounds;
            if (trial.ticks < 212 && !(travel > 1 && trial.movingShot)) return;
            try {
                test.assertTrue(travel > 1 && trial.movingShot, "Travel=" + travel + " MG=" + rounds
                        + " position=" + tank.position() + " target=" + ((PathfinderMob)tank.getNthEntity(0)).getTarget()
                        + " enemy=" + trial.enemy.position() + " throttle=" + trial.throttle + " acquired=" + trial.acquired
                        + " clear=" + CombatSenses.clear(tank, tank.getShootPos("MachineGun", 1), CombatSenses.aimPoint(trial.enemy))
                        + " yaw=" + tank.getYRot() + " start=" + trial.start);
                test.succeed();
            } finally {
                trial.enemy.discard();
                remove(tank);
                for (var pos : chunks) level.setChunkForced(pos.x, pos.z, false);
                for (int x = 4; x <= 18; x++) for (int z = 1; z <= 20; z++) test.setBlock(x, 216, z, Blocks.AIR);
            }
        });
    }
}
