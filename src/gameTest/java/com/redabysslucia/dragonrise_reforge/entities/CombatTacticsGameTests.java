package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.PeacekeeperEntity.Uniform;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class CombatTacticsGameTests {
    private static PeacekeeperEntity soldier(GameTestHelper test, int x, int z) {
        return test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.CHINA).get(), x, 2, z);
    }

    @GameTest(template = "dr_sbw_floor", batch = "combat_distance")
    public static void infantryRange(GameTestHelper test) {
        var shooter = soldier(test, 5, 10);
        var enemy = test.spawn(ModEntities.TERRORIST.get(), 16, 2, 10);
        // Keep long tests over the loaded template, with no terrain between the two entities.
        Vec3 origin = new Vec3(shooter.getX(), 152, shooter.getZ());
        shooter.setPos(origin);
        var senses = shooter.combat().senses;
        var gun = MobGunData.from(shooter).gunData();
        int ammo = gun.ammo.get();
        enemy.setPos(origin.add(0, 121, 0));
        senses.tick();
        test.assertTrue(shooter.getTarget() == null, "Saw infantry beyond 120");
        enemy.setPos(origin.add(0, 116, 0));
        shooter.tickCount += 20;
        senses.tick();
        test.assertTrue(shooter.getTarget() == enemy, "Did not acquire at 116, target=" + shooter.getTarget()
                + " clear=" + CombatSenses.clear(shooter, shooter.getEyePosition(), CombatSenses.aimPoint(enemy))
                + " distance=" + shooter.distanceTo(enemy));
        var goal = new InfantryCombatGoal(shooter);
        goal.start();
        enemy.setPos(origin.add(0, 81, 0));
        for (int tick = 0; tick < 45; tick++) {
            shooter.tickCount++;
            goal.tick();
        }
        test.assertTrue(gun.ammo.get() == ammo, "Fired outside 80");
        enemy.setPos(origin.add(0, 79, 0));
        for (int tick = 0; tick < 32; tick++) {
            shooter.tickCount++;
            goal.tick();
        }
        test.assertTrue(gun.ammo.get() < ammo, "Did not engage at 79");
        double height = (CombatSenses.aimPoint(enemy).y - enemy.getY()) / enemy.getBbHeight();
        test.assertTrue(height > .62 && height < .75, "Aim point outside upper chest");
        goal.stop();
        shooter.discard();
        enemy.discard();
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "combat_friendly")
    public static void friendlyLane(GameTestHelper test) {
        var shooter = soldier(test, 3, 10);
        var friend = soldier(test, 9, 10);
        var enemy = test.spawn(ModEntities.TERRORIST.get(), 17, 2, 10);
        var gun = MobGunData.from(shooter).gunData();
        int ammo = gun.ammo.get();
        shooter.combat().senses.tick();
        var order = new InfantryCombatGoal(shooter);
        order.start();
        test.assertTrue(FireLanes.crosses(shooter, friend.position()), "Buddy missed the firing lane");
        for (int tick = 0; tick < 42; tick++) {
            shooter.tickCount++;
            order.tick();
        }
        test.assertTrue(gun.ammo.get() == ammo, "Fired through a friendly soldier");
        friend.setPos(friend.position().add(0, 0, 5));
        for (int tick = 0; tick < 32; tick++) {
            shooter.tickCount++;
            order.tick();
        }
        test.assertTrue(gun.ammo.get() < ammo, "Never resumed firing");
        order.stop();
        shooter.discard();
        friend.discard();
        enemy.discard();
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "combat_queue")
    public static void queueBehindPillar(GameTestHelper test) {
        for (int x = 3; x <= 19; x++) for (int z = 2; z <= 18; z++) test.setBlock(x, 1, z, Blocks.STONE);
        for (int y = 2; y <= 4; y++) test.setBlock(11, y, 12, Blocks.OBSIDIAN);
        Vec3 threat = Vec3.atCenterOf(test.absolutePos(new BlockPos(11, 3, 21)));
        var team = new PeacekeeperEntity[]{soldier(test, 9, 10), soldier(test, 13, 9), soldier(test, 10, 7)};
        var places = new HashSet<BlockPos>();
        test.runAfterDelay(5, () -> {
            for (var member : team) {
                var movement = member.combat().movement;
                movement.tick(threat, false, true, false);
                BlockPos slot = movement.cover();
                var check = test.absolutePos(new BlockPos(11, 2, 11));
                test.assertTrue(slot != null && places.add(slot), "Squad failed to reserve a separate place " + places
                        + " agent=" + member.position() + " near=" + check + " grounded=" + member.onGround()
                        + " path=" + member.getNavigation().createPath(check, 0));
                test.assertTrue(slot.getZ() < test.absolutePos(new BlockPos(11, 2, 12)).getZ(), "Wrong side of cover");
                test.assertTrue(!CombatSenses.clear(member, Vec3.atBottomCenterOf(slot).add(0,.8,0), threat), "Open slot");
            }
            test.assertTrue(places.stream().map(BlockPos::getZ).distinct().count() == 3, "No rear ranks at a narrow pillar");
            for (var member : team) member.discard();
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "combat_tank")
    public static void tankSight(GameTestHelper test) {
        var tank = test.spawn(ModEntities.T55A.get(), 11, 3, 5);
        var driver = test.spawn(ModEntities.TERRORIST_DRIVER.get(), 11, 3, 6);
        var target = soldier(test, 11, 18);
        test.assertTrue(tank.boardSeat(driver, 0), "Driver could not mount");
        var from = tank.position();
        test.assertTrue(CombatSenses.inView(tank, from.add(0,0,16)), "No hull vision");
        test.assertTrue(!CombatSenses.inView(tank, from.add(0,0,-16)), "Rear visible without turret");
        test.assertTrue(!CombatSenses.inView(tank, from.add(16,0,0)), "Side visible without turret");
        tank.setTurretYaw(0, 180);
        test.assertTrue(CombatSenses.inView(tank, from.add(0,0,-16)), "Turret view ignored");
        test.assertTrue(CombatSenses.inView(tank, from.add(0,0,16)), "Turning turret disabled hull view");
        test.assertTrue(PatrolFireControl.inRange(tank, from.add(0,0,279), false)
                && !PatrolFireControl.inRange(tank, from.add(0,0,281), false), "Incorrect 280 sight");
        test.assertTrue(PatrolFireControl.inRange(tank, from.add(0,0,179), true)
                && !PatrolFireControl.inRange(tank, from.add(0,0,181), true), "Incorrect 180 fire range");
        tank.setTurretYaw(0, 0);
        driver.combat().senses.tick();
        test.assertTrue(driver.getTarget() == target, "No forward target");
        target.setPos(from.add(0,0,-3));
        driver.combat().senses.tick();
        test.assertTrue(driver.getTarget() == null, "Kept target behind tank");
        // Exercise the actual long sight trace above the template, past vanilla's 128 block cap.
        var sky = new Vec3(from.x, 128, from.z);
        tank.setPos(sky);
        target.setPos(sky.add(0, 184, 14));
        driver.tickCount += 20;
        driver.combat().senses.tick();
        test.assertTrue(driver.getTarget() == target, "Could not acquire beyond vanilla visibility, target=" + driver.getTarget()
                + " muzzle=" + tank.getShootPos("MachineGun", 1f) + " to=" + target.position()
                + " clear=" + CombatSenses.clear(tank, tank.getShootPos("MachineGun", 1f), CombatSenses.aimPoint(target)));
        var orders = new PatrolFireControl(driver);
        test.assertTrue(orders.tick(tank) == target, "Failed to track distant target");
        target.setPos(sky.add(0, 281, 14));
        driver.combat().senses.tick();
        test.assertTrue(driver.getTarget() == null, "Held distant contact beyond 280");
        target.discard();
        driver.discard();
        tank.discard();
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "combat_flee")
    public static void fleeOccupiedTank(GameTestHelper test) {
        var tank = test.spawn(ModEntities.T55A.get(), 11, 3, 19);
        var driver = test.spawn(ModEntities.TERRORIST_DRIVER.get(), 11, 3, 18);
        var soldier = soldier(test, 11, 8);
        var start = soldier.position();
        soldier.combat().senses.tick();
        test.assertTrue(soldier.combat().senses.danger() == null, "Panicked at parked tank");
        test.assertTrue(tank.boardSeat(driver, 0), "Missing crew");
        driver.setNoAi(true);
        test.runAfterDelay(36, () -> {
            test.assertTrue(soldier.getTarget() == null && soldier.combat().senses.danger() != null,
                    "Rifleman kept attacking a tank");
            test.assertTrue(soldier.position().distanceToSqr(tank.position()) > start.distanceToSqr(tank.position()) + 2
                    || soldier.combat().movement.cover() != null, "No escape or cover");
            soldier.discard();
            driver.discard();
            tank.discard();
            test.succeed();
        });
    }
}
