package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.projectile.SmokeDecoyEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class TankSmokeGameTests {
    private static final BlockPos START = new BlockPos(11, 38, 11);

    // Let the actual entity, goals, turret servos and SBW firing cycle run without stepping them by hand.
    @GameTest(template = "dr_sbw_floor", batch = "smoke_live", timeoutTicks = 550)
    public static void smokeSuppression(GameTestHelper test) {
        var field = new AirRaidGameTests.TestField(test, START);
        field.player.setGameMode(GameType.CREATIVE);
        field.fill(-10, -1, -5, 10, -1, 44, Blocks.STONE);
        field.fill(-2, 0, 0, 2, 5, 40, Blocks.AIR);
        AirRaidGameTests.onLoadedRange(test, field.origin.offset(-10, 0, -6), field.origin.offset(10, 0, 45),
                field::close, () -> {
            var tank = TankCrewGameTests.patrol(test, "t55a", START);
            tank.addTag("dr_hold");
            tank.addTag("dr_def_owned");
            var driver = (TerroristEntity)tank.getNthEntity(0);
            var gunner = (TerroristEntity)tank.getNthEntity(1);
            var source = test.spawn(ModEntities.T55A.get(), START.south(34).east(7));
            var player = field.player;
            var smoke = new SmokeDecoyEntity(test.getLevel());
            return new Runnable() {
                int tick, blind, rounds, fired;
                Vec3 initial;
                @Override public void run() {
                    if (++tick < 20) return;
                    if (tick == 20) {
                        test.assertTrue(source.boardSeat(player, 0), "Test driver could not board");
                        smoke.decoyShoot(source, Vec3.ZERO, 0, 0);
                        player.stopRiding();
                        source.discard();
                        player.setGameMode(GameType.SURVIVAL);
                        player.setNoGravity(true);
                        initial = tank.position().add(0, 0.5, 32);
                    }
                    player.setPos(blind > 0 ? initial.add(7, 0, 0) : initial);
                    player.setDeltaMovement(Vec3.ZERO);
                    player.setHealth(player.getMaxHealth());
                    if (tick == 65) {
                        test.assertTrue(driver.getTarget() == player && gunner.getTarget() == player
                                && tank.getAmmoCount("MachineGun") < 256, "No clear initial engagement");
                        smoke.setPos(tank.getShootPos("MachineGun", 1f).lerp(CombatSenses.aimPoint(player), .5));
                        smoke.setDeltaMovement(Vec3.ZERO);
                        smoke.setLife(92);
                        test.getLevel().addFreshEntity(smoke);
                    }
                    if (tick <= 65 || smoke.tickCount <= smoke.getIgniteTime() + 1) return;
                    if (!smoke.isRemoved()) {
                        test.assertTrue(driver.getTarget() == null && gunner.getTarget() == null
                                && tank.aiTurretTarget("main") == null && tank.aiTurretTarget("station") == null,
                                "Live lock in smoke at " + smoke.tickCount);
                        if (++blind == 1) {
                            rounds = tank.getAmmoCount("MachineGun");
                        }
                        if (blind == 70) {
                            fired = rounds - tank.getAmmoCount("MachineGun");
                            test.assertTrue(fired > 0, "No live suppression, rounds=" + rounds);
                        }
                        if (blind > 70) test.assertTrue(tank.getAmmoCount("MachineGun") == rounds-fired, "Kept firing");
                        return;
                    }
                    if (tick < 190) return;
                    try {
                        test.assertTrue(blind > 70 && !TankSmoke.applies(driver, tank) && driver.getTarget() == player
                                && player.getStringUUID().equals(tank.aiTurretTarget("main")),
                                "No live reacquisition after expiry, blind=" + blind);
                        System.out.println("[DR smoke] live suppressed rounds=" + fired + " blind ticks checked=" + blind);
                    } finally {
                        TankCrewGameTests.remove(tank);
                        field.close();
                    }
                    test.succeed();
                }
            };
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_smoke", timeoutTicks = 400)
    public static void vehicleSmoke(GameTestHelper test) {
        var field = new AirRaidGameTests.TestField(test, START);
        field.player.setGameMode(GameType.CREATIVE);
        field.fill(-10, -1, -5, 10, -1, 52, Blocks.STONE);
        field.fill(-2, 0, 0, 31, 5, 42, Blocks.AIR);
        AirRaidGameTests.onLoadedRange(test, field.origin.offset(-20, 0, -6), field.origin.offset(20, 0, 54),
                field::close, () -> {
            var tank = TankCrewGameTests.patrol(test, "t55a", START);
            tank.addTag("dr_danger_raid");
            tank.addTag("dr_hold");
            var driver = (TerroristEntity)tank.getNthEntity(0);
            var gunner = (TerroristEntity)tank.getNthEntity(1);
            var player = field.player;
            var source = test.spawn(ModEntities.T55A.get(), START.south(38));
            var main = new PatrolFireControl(driver);
            var station = new TankGunnerGoal(gunner);
            var sight = driver.combat().senses;
            var second = gunner.combat().senses;
            return new Runnable() {
                int age;
                @Override public void run() {
                    if (++age != 16) return;
                    try {
                        tank.setYRot(0);
                        tank.setTurretYaw(0, 0);
                        tank.setTurretYaw(1, 0);
                        Vec3 front = tank.position().add(0, 0, 38);
                        source.setPos(front);
                        player.setGameMode(GameType.SURVIVAL);
                        player.setPos(front);
                        test.assertTrue(source.boardSeat(player, 0), "No player driver");
                        tank.alertCrew(player);
                        main.tick(tank);
                        station.tick();
                        Vec3 seen = main.firingPoint(tank);
                        Vec3 origin = tank.getShootPos("MachineGun",1f);
                        var obstacle = tank.level().clip(new net.minecraft.world.level.ClipContext(origin, CombatSenses.aimPoint(source),
                                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, tank));
                        test.assertTrue(seen != null && driver.getTarget() == player && gunner.getTarget() == player
                                && sight.locked(tank, player) && second.locked(tank, player)
                                && player.getStringUUID().equals(tank.aiTurretTarget("main"))
                                && player.getStringUUID().equals(tank.aiTurretTarget("station")), "No initial lock: "
                                + seen + " driver=" + (tank.getActiveDriver()==driver) + " hostile=" + sight.hostile(player)
                                + " attack=" + driver.canAttack(player) + " main=" + tank.aiTurretTarget("main")
                                + " station=" + tank.aiTurretTarget("station") + " alerts=" + sight.locked(tank,player)
                                + "/" + second.locked(tank,player) + " targets=" + driver.getTarget() + "/" + gunner.getTarget()
                                + " pos=" + tank.position() + " aim=" + CombatSenses.aimPoint(source)
                                + " muzzle=" + origin + " hit=" + obstacle.getType() + " " + obstacle.getBlockPos()
                                + " loaded=" + LoadedFlight.limit(tank.level(),origin,CombatSenses.aimPoint(source).subtract(origin)));
                        source.setDecoyCount(1);
                        source.setDecoyInputDown(true);
                        source.releaseSmokeDecoy(new Vec3(0, 0, -1));
                        var salvo = test.getLevel().getEntitiesOfClass(SmokeDecoyEntity.class, source.getBoundingBox().inflate(6));
                        test.assertTrue(salvo.size() == 8 && !TankSmoke.obscured(driver, tank, seen), "Pre-ignition");
                        for (var smoke : salvo) {
                            test.assertTrue(smoke.getIgniteTime() == 4 && smoke.getLife() == 400, "SBW lifecycle");
                            for (int i = 0; i < smoke.getIgniteTime(); i++) {
                                smoke.tickCount++;
                                smoke.tick();
                            }
                        }
                        test.assertTrue(TankSmoke.obscured(driver, tank, seen), "Real player salvo missed the sight line");
                        // Use one repeatable, central cloud for the exact edge, movement and expiry assertions.
                        for (int i = 1; i < salvo.size(); i++) salvo.get(i).discard();
                        var cloud = salvo.get(0);
                        Vec3 muzzle = tank.getShootPos("MachineGun", 1f);
                        Vec3 center = muzzle.lerp(seen, .50);
                        cloud.setPos(center);
                        Vec3 side = seen.add(29, 0, 0);
                        test.assertTrue(!TankSmoke.blocks(driver, tank, muzzle, side)
                                && !TankSmoke.blocks(driver, tank, muzzle, muzzle.lerp(center, .25))
                                && !TankSmoke.blocks(driver, tank, muzzle, seen.add(0, 30, 0)), "Off-axis occlusion");
                        tank.turretAutoAimFromUuid(player.getStringUUID(), driver, "main");
                        test.assertTrue(tank.aiTurretTarget("main") == null, "Native servo retained UUID");
                        int rounds = tank.getAmmoCount("MachineGun");
                        int cannon = tank.getAmmoCount("Cannon");
                        for (int tick = 1; tick <= 65; tick++) {
                            driver.tickCount++;
                            gunner.tickCount++;
                            if (tick == 2) source.setPos(front.add(7, 0, 0));
                            if (tick == 4) tank.alertCrew(player);
                            sight.tick();
                            second.tick();
                            main.tick(tank);
                            station.tick();
                            test.assertTrue(driver.getTarget() == null && gunner.getTarget() == null
                                    && !sight.locked(tank, player) && !second.locked(tank, player)
                                    && tank.aiTurretTarget("main") == null && tank.aiTurretTarget("station") == null,
                                    "Reacquired in smoke at " + tick);
                            test.assertTrue(tick <= 64 ? seen.equals(main.firingPoint(tank)) : !main.hasContact(),
                                    "Wrong suppression point or lifetime at " + tick + " " + main.firingPoint(tank));
                        }
                        test.assertTrue(tank.getAmmoCount("Cannon") == cannon, "Direct cannon fire in smoke");
                        var cold = new PatrolFireControl(driver);
                        test.assertTrue(cold.tick(tank) == null && !cold.hasContact(), "Blind acquisition");
                        long start = System.nanoTime();
                        int hits = 0;
                        for (int i = 0; i < 100000; i++)
                            if (TankSmoke.blocks(driver, tank, muzzle, (i & 1) == 0 ? seen : side)) hits++;
                        System.out.println("[DR smoke] 100000 mixed rays ns=" + (System.nanoTime()-start)
                                + " hits=" + hits + " coax debit=" + (rounds-tank.getAmmoCount("MachineGun")));
                        test.assertTrue(hits == 50000, "Line test mismatch");
                        source.setPos(front.add(29, 0, 0));
                        driver.tickCount += 20;
                        sight.tick();
                        test.assertTrue(driver.getTarget() == player, "No reacquisition outside smoke, aim="
                                + CombatSenses.aimPoint(source) + " origin=" + origin + " player=" + player.position()
                                + " obscured=" + TankSmoke.obscured(driver,tank,CombatSenses.aimPoint(source))
                                + " clear=" + CombatSenses.clear(tank,origin,CombatSenses.aimPoint(source))
                                + " view=" + CombatSenses.inView(tank,CombatSenses.aimPoint(source)));
                        source.setPos(front);
                        driver.tickCount++;
                        sight.tick();
                        test.assertTrue(driver.getTarget() == null, "No break on reentry");
                        cloud.tickCount = cloud.getLife();
                        test.assertTrue(TankSmoke.obscured(driver, tank, seen), "Early expiry");
                        cloud.tickCount++;
                        cloud.tick();
                        // Removal callbacks are deferred until the level finishes its tick. The ray must clear immediately.
                        test.assertTrue(cloud.isRemoved() && !TankSmoke.obscured(driver, tank, seen), "Expired smoke still opaque");
                        tank.setTurretYaw(0, 0);
                        tank.setTurretYaw(1, 0);
                        driver.tickCount += 20;
                        gunner.tickCount += 20;
                        sight.tick();
                        second.tick();
                        test.assertTrue(driver.getTarget() == player && gunner.getTarget() == player
                                && main.tick(tank) == player, "No reacquisition after expiry, main=" + driver.getTarget()
                                + " station=" + gunner.getTarget() + " view=" + CombatSenses.stationView(tank, seen));
                    } finally {
                        test.getLevel().getEntitiesOfClass(SmokeDecoyEntity.class, tank.getBoundingBox().inflate(85))
                                .forEach(SmokeDecoyEntity::discard);
                        player.stopRiding();
                        source.discard();
                        TankCrewGameTests.remove(tank);
                        field.close();
                    }
                    test.succeed();
                }
            };
        });
    }
}
