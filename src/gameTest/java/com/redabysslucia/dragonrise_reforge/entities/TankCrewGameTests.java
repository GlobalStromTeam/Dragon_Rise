package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.PeacekeeperEntity.Uniform;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class TankCrewGameTests {
    static PatrolTankEntity patrol(GameTestHelper test, String id, int z) {
        return patrol(test, id, new BlockPos(11, 3, z));
    }

    static PatrolTankEntity patrol(GameTestHelper test, String id, BlockPos spawn) {
        var level = test.getLevel();
        var pos = test.absolutePos(spawn);
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPosition(pos.getCenter());
        level.getServer().getCommands().performPrefixedCommand(source, "function dragonrise_reforge:spawn/" + id + "_patrol");
        // Vehicle physics can move the hull a few blocks before the command
        // callback queries the entity list. Keep the lookup local to this test
        // while allowing that first asynchronous integration step.
        var tanks = level.getEntitiesOfClass(PatrolTankEntity.class, new AABB(pos).inflate(12),
                v -> id.equals(ForgeRegistries.ENTITY_TYPES.getKey(v.getType()).getPath()));
        test.assertTrue(tanks.size() == 1, "Expected one " + id + " at " + pos + ", found " + tanks.size()
                + ", ticking=" + level.isPositionEntityTicking(pos));
        return tanks.get(0);
    }

    static void remove(PatrolTankEntity tank) {
        for (var passenger : tank.getPassengers()) passenger.discard();
        tank.discard();
    }

    @GameTest(template = "dr_sbw_floor", batch = "crew_t55", timeoutTicks = 140)
    public static void t55Crew(GameTestHelper test) { fire(test, "t55a"); }

    @GameTest(template = "dr_sbw_floor", batch = "crew_t72", timeoutTicks = 140)
    public static void t72Crew(GameTestHelper test) { fire(test, "t72b3"); }

    @GameTest(template = "dr_sbw_floor", batch = "crew_leopard", timeoutTicks = 140)
    public static void leopardCrew(GameTestHelper test) { fire(test, "leopard_1"); }

    @GameTest(template = "dr_sbw_floor", batch = "crew_leclerc", timeoutTicks = 140)
    public static void leclercCrew(GameTestHelper test) { fire(test, "amx56"); }

    private static void fire(GameTestHelper test, String id) {
        var tank = patrol(test, id, 4);
        var driver = (PathfinderMob)tank.getNthEntity(0);
        var operator = (PathfinderMob)tank.getNthEntity(1);
        boolean hostile = id.equals("t55a");
        test.assertTrue(tank.getPassengers().size() == 2, "Expected two crew in " + id);
        test.assertTrue(ArmoredCarGoal.isDriving(driver, tank) && PatrolTankEntity.gunner(operator, tank)
                && (driver instanceof TerroristEntity) == hostile && (operator instanceof TerroristEntity) == hostile,
                "Wrong faction or seat " + id);
        test.assertTrue(((ArmedNpc)driver).hiddenInVehicle() && !((ArmedNpc)operator).canUseHands()
                && ((ArmedNpc)operator).hiddenInVehicle() == id.equals("amx56"), "Wrong passenger visibility " + id);

        class Trial {
            int ticks, personal, coax, station;
            PathfinderMob enemy;
            boolean tracking;
        }
        var trial = new Trial();
        // Use one callback. Mutating GameTest's tick map from inside a delayed action is unsafe.
        test.onEachTick(() -> {
            if (++trial.ticks < 18) return;
            var rifle = MobGunData.from(operator).gunData();
            if (trial.ticks == 18) {
                trial.personal = rifle.ammo.get();
                trial.coax = tank.getAmmoCount("MachineGun");
                trial.station = tank.getAmmoCount(TankGunnerGoal.WEAPON);
                test.assertTrue(trial.coax > 0 && trial.station > 0, "Empty belt " + id);
                trial.enemy = hostile ? test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.CHINA).get(), 11, 3, 19)
                        : test.spawn(ModEntities.TERRORIST.get(), 11, 3, 19);
                trial.enemy.setNoAi(true);
                trial.enemy.setNoGravity(true);
                trial.enemy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                trial.enemy.setHealth(1000);
                Vec3 aim = tank.getShootPos(TankGunnerGoal.WEAPON, 1f);
                trial.enemy.setPos(tank.getX(), aim.y - trial.enemy.getBbHeight() * .69, tank.getZ() + 15);
                return;
            }
            var enemy = trial.enemy;
            trial.tracking |= enemy.isAlive() && driver.getTarget() == enemy && operator.getTarget() == enemy;
            int rounds = tank.getAmmoCount(TankGunnerGoal.WEAPON);
            int coax = tank.getAmmoCount("MachineGun");
            boolean fired = rounds < trial.station && coax < trial.coax && enemy.getHealth() < 1000;
            if (trial.ticks < 110 && !(fired && trial.tracking)) return;
            try {
                test.assertTrue(trial.tracking, "Never tracked together " + id + " main=" + driver.getTarget()
                        + " station=" + operator.getTarget() + " health=" + enemy.getHealth()
                        + " passenger=" + operator.isPassenger() + " operatorTicks=" + operator.tickCount
                        + " view=" + CombatSenses.stationView(tank, CombatSenses.aimPoint(enemy))
                        + " clear=" + CombatSenses.clear(tank, tank.getShootPos(TankGunnerGoal.WEAPON, 1f),
                                CombatSenses.aimPoint(enemy)) + " stationRounds=" + rounds);
                test.assertTrue(fired, "Missing weapon fire " + id + " station=" + rounds + "/" + trial.station
                        + " coax=" + coax + "/" + trial.coax + " health=" + enemy.getHealth() + " yaw="
                        + tank.getTurretYaw(1) + " muzzle=" + tank.getShootPos(TankGunnerGoal.WEAPON, 1f));
                test.assertTrue(rifle.ammo.get() == trial.personal, "Gunner fired handheld weapon");
                operator.stopRiding();
                test.assertTrue(tank.aiTurretTarget("station") == null, "Stale station target");
                test.succeed();
            } finally {
                enemy.discard();
                operator.discard();
                remove(tank);
            }
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "crew_formation")
    public static void peacekeeperArmor(GameTestHelper test) {
        var level = test.getLevel();
        var center = test.absolutePos(new BlockPos(11, 3, 11));
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPosition(center.getCenter());
        level.getServer().getCommands().performPrefixedCommand(source, "function dragonrise_reforge:spawn/peacekeepers_armor");
        var tanks = level.getEntitiesOfClass(PatrolTankEntity.class, new AABB(center).inflate(13), PatrolTankEntity::peacekeeperTank);
        try {
            test.assertTrue(tanks.size() == 3 && tanks.stream().map(tank -> tank.getType()).distinct().count() == 3,
                    "Missing peacekeeper tank in formation");
            for (var tank : tanks) {
                test.assertTrue(tank.getNthEntity(0) instanceof PeacekeeperEntity driver
                        && tank.getNthEntity(1) instanceof PeacekeeperEntity gunner
                        && driver.isAlliedTo(gunner) && !driver.canAttack(gunner), "Wrong formation crew");
            }
        } finally {
            tanks.forEach(TankCrewGameTests::remove);
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "crew_board", timeoutTicks = 130)
    public static void assignedPeacekeeperTank(GameTestHelper test) {
        var tank = test.spawn(ModEntities.LEOPARD_1.get(), 11, 3, 11);
        var driver = test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.ITALY).get(), 14, 3, 11);
        tank.setEnergy(tank.getMaxEnergy());
        test.runAfterDelay(24, () -> {
            test.assertTrue(!driver.isPassenger(), "Claimed ordinary player tank");
            tank.addTag("dr_un_patrol");
        });
        test.runAfterDelay(95, () -> {
            try {
                test.assertTrue(tank.getNthEntity(0) == driver && tank.getNthEntity(1) instanceof PeacekeeperEntity,
                        "Assigned Leopard did not receive a driver and gunner");
            } finally {
                remove(tank);
                driver.discard();
            }
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "crew_report")
    public static void flankReport(GameTestHelper test) {
        var tank = patrol(test, "t72b3", 10);
        var driver = (PeacekeeperEntity)tank.getNthEntity(0);
        var operator = (PeacekeeperEntity)tank.getNthEntity(1);
        var enemy = test.spawn(ModEntities.TERRORIST.get(), 19, 3, 10);
        try {
            tank.setTurretYaw(0, 0);
            tank.setTurretYaw(1, 90);
            driver.combat().senses.tick();
            operator.combat().senses.tick();
            test.assertTrue(driver.getTarget() == null && operator.getTarget() == enemy, "Incorrect side vision");
            var goal = new ArmoredCarGoal(driver);
            goal.start();
            float initial = tank.getTurretYaw(0);
            goal.tick();
            test.assertTrue(tank.getTurretYaw(0) > initial && driver.getTarget() == null,
                    "No turn toward station report or fire control acquired through blind sector");
            for (int i = 0; i < 15; i++) goal.tick();
            driver.tickCount += 20;
            driver.combat().senses.tick();
            test.assertTrue(driver.getTarget() == enemy, "Main gun did not reacquire reported infantry");
            goal.stop();
        } finally {
            enemy.discard();
            remove(tank);
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "crew_sweep", timeoutTicks = 190)
    public static void idleSearch(GameTestHelper test) {
        var tank = patrol(test, "amx56", 10);
        boolean[] moved = new boolean[2];
        Vec3 start = tank.position();
        int initial = tank.getAmmoCount("Cannon");
        test.onEachTick(() -> {
            for (int seat = 0; seat < 2; seat++) if (Math.abs(tank.getTurretYaw(seat)) > 15) moved[seat] = true;
        });
        test.runAfterDelay(145, () -> {
            try {
                test.assertTrue(tank.position().subtract(start).horizontalDistance() > .4,
                        "No patrol travel: " + start + " -> " + tank.position() + " yaw=" + tank.getYRot()
                                + " throttle=" + tank.forwardInputDown());
                test.assertTrue(moved[0] && moved[1], "Idle turrets did not sweep " + moved[0] + "/" + moved[1]);
                test.assertTrue(tank.aiTurretTarget("station") == null && tank.aiTurretTarget("main") == null,
                        "Unexpected contact on idle scan: " + ((PathfinderMob)tank.getNthEntity(0)).getTarget()
                                + " / " + ((PathfinderMob)tank.getNthEntity(1)).getTarget());
                test.assertTrue(initial == 1 && tank.getAmmoCount("Cannon") == initial, "Idle cannon ammo "
                        + initial + " -> " + tank.getAmmoCount("Cannon"));
                test.succeed();
            } finally {
                remove(tank);
            }
        });
    }
}
