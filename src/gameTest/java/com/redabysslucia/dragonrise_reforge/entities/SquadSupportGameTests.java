package com.redabysslucia.dragonrise_reforge.entities;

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

import static com.redabysslucia.dragonrise_reforge.entities.ArmoredCarGoal.*;
import static com.redabysslucia.dragonrise_reforge.entities.TankCrewGameTests.*;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class SquadSupportGameTests {
    @GameTest(template = "dr_sbw_floor", batch = "tank_spacing", timeoutTicks = 190)
    public static void tankSpacing(GameTestHelper test) {
        var tank = patrol(test, "t55a", 10);
        var driver = (TerroristEntity)tank.getNthEntity(0);
        class Trial { int ticks; Vec3 start; PatrolTankEntity other; boolean reversed; }
        var trial = new Trial();
        test.onEachTick(() -> {
            if (++trial.ticks < 35) return;
            if (trial.ticks == 35) {
                trial.start = tank.position();
                trial.other = test.spawn(ModEntities.T72B3.get(), 11, 3, 19);
                var rider = test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.CHINA).get(), 10, 3, 18);
                rider.setNoAi(true);
                trial.other.setInvulnerable(true);
                test.assertTrue(trial.other.boardSeat(rider, 0), "No opposing crew");
                return;
            }
            trial.reversed |= tank.backInputDown() && !tank.forwardInputDown();
            double travel = trial.start.z - tank.getZ();
            if (trial.ticks < 155 && !(trial.reversed && travel > .4)) return;
            try {
                test.assertTrue(trial.reversed && travel > .4, "No physical separation, travel=" + travel
                        + " reversed=" + trial.reversed + " target=" + driver.getTarget() + " pos=" + tank.position());
                var nav = new TankNavigator(driver);
                nav.start(tank);
                var here = tank.position();
                test.assertTrue(nav.duel(tank, here.add(0, 0, 55), true) == REVERSE, "No retreat at 55");
                test.assertTrue(nav.duel(tank, here.add(0, 0, 75), true) == REVERSE, "Retreat ended too early");
                test.assertTrue(nav.duel(tank, here.add(0, 0, 81), true) == BRAKE, "No stop at 81");
                test.assertTrue(nav.duel(tank, here.add(0, 0, 125), true) == BRAKE, "Closed unnecessarily");
                test.succeed();
            } finally {
                remove(trial.other);
                remove(tank);
            }
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_aid")
    public static void tankCallsForHelp(GameTestHelper test) {
        var caller = patrol(test, "t72b3", new BlockPos(5, 3, 14));
        var ally = patrol(test, "leopard_1", new BlockPos(16, 3, 15));
        var driver = (PeacekeeperEntity)ally.getNthEntity(0);
        var gunner = (PeacekeeperEntity)ally.getNthEntity(1);
        var foot = test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.FRANCE).get(), 8, 3, 16);
        var opponent = test.spawn(ModEntities.TERRORIST.get(), 15, 3, 3);
        var neutral = test.spawn(ModEntities.TERRORIST_SNIPER.get(), 16, 3, 4);
        try {
            caller.onHurt(1, foot, true);
            test.assertTrue(driver.combat().senses.rally() == null, "Friendly fire raised an alarm");
            caller.hurt(opponent.damageSources().mobAttack(opponent), 2);
            var senses = driver.combat().senses;
            senses.tick();
            foot.combat().senses.tick();
            test.assertTrue(caller.position().equals(senses.rally()) && caller.position().equals(gunner.combat().senses.rally()),
                    "Nearby tank seats missed the call");
            test.assertTrue(foot.getTarget() == opponent && foot.combat().senses.rally() != null,
                    "Infantry did not help the tank");
            test.assertTrue(neutral.combat().senses.rally() == null, "Broadcast reached wrong faction");
            test.assertTrue(driver.getTarget() == null && !senses.locked(ally, opponent), "Report bypassed rear blind sector");
            var order = new ArmoredCarGoal(driver);
            order.start();
            order.tick();
            test.assertTrue(ally.leftInputDown() || ally.rightInputDown(), "Supporting hull did not turn");
            ally.setTurretYaw(0, 180);
            driver.tickCount += 16;
            senses.tick();
            test.assertTrue(driver.getTarget() == opponent, "No engagement after turning to the threat");
            ally.onHurt(1, neutral, true);
            senses.tick();
            test.assertTrue(senses.locked(ally, neutral) && senses.rally() == null, "Own damage did not override assistance");
            order.stop();
            test.succeed();
        } finally {
            remove(caller);
            remove(ally);
            foot.discard();
            opponent.discard();
            neutral.discard();
        }
    }

    @GameTest(template = "dr_sbw_floor", batch = "infantry_aid")
    public static void infantryRelief(GameTestHelper test) {
        for (int x = 1; x <= 20; x++) for (int z = 1; z <= 20; z++) test.setBlock(x, 1, z, Blocks.STONE);
        for (int x = 2; x <= 20; x++) for (int y = 2; y <= 7; y++) test.setBlock(x, y, 18, Blocks.OBSIDIAN);
        var caller = test.spawn(ModEntities.TERRORIST.get(), 11, 2, 16);
        var ally = test.spawn(ModEntities.TERRORIST_SNIPER.get(), 11, 2, 3);
        var distant = test.spawn(ModEntities.TERRORIST.get(), 5, 1, 5);
        distant.setPos(distant.position().add(0, 70, 0));
        var enemy = test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.FRANCE).get(), 11, 2, 20);
        enemy.setNoAi(true);
        var tank = patrol(test, "t55a", new BlockPos(5, 3, 5));
        var driver = (TerroristEntity)tank.getNthEntity(0);
        var senses = ally.combat().senses;
        // GroundPathNavigation cannot start a path on the spawn tick, before landing.
        test.runAfterDelay(7, () -> {
            test.assertTrue(caller.hurt(enemy.damageSources().mobAttack(enemy), 1), "No damage to caller");
            senses.tick();
            test.assertTrue(ally.getTarget() == null && caller.position().equals(senses.rally()), "Missing rally behind cover");
            test.assertTrue(driver.combat().senses.rally() != null, "Armour ignored friendly infantry");
            test.assertTrue(distant.combat().senses.rally() == null, "Distant soldier received local help");
            Vec3 report = senses.bearing();
            enemy.setPos(enemy.position().add(3, 0, 0));
            senses.tick();
            test.assertTrue(report.equals(senses.bearing()) && ally.getTarget() == null, "Tracked attacker through cover");
        });
        test.runAfterDelay(37, () -> {
            try {
                test.assertTrue(ally.getZ() > test.absolutePos(new BlockPos(11, 2, 5)).getZ() && ally.getTarget() == null,
                        "No approach to casualty: " + ally.position() + " target=" + ally.getTarget()
                                + " grounded=" + ally.onGround() + " rally=" + senses.rally());
                ally.tickCount += 241;
                senses.tick();
                test.assertTrue(senses.rally() == null && !new InfantryCombatGoal(ally).canUse(), "Stale order after timeout");
                test.succeed();
            } finally {
                caller.discard();
                ally.discard();
                distant.discard();
                enemy.discard();
                remove(tank);
            }
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "armor_aid")
    public static void antiTankRelief(GameTestHelper test) {
        var caller = test.spawn(ModEntities.TERRORIST.get(), 11, 2, 12);
        var foot = test.spawn(ModEntities.TERRORIST.get(), 9, 2, 3);
        var at = test.spawn(ModEntities.TERRORIST_ANTI_TANK.get(), 12, 2, 3);
        var hostile = patrol(test, "amx56", 19);
        try {
            caller.combat().senses.requestHelp(CombatSenses.sourceOf(hostile));
            foot.combat().senses.tick();
            at.combat().senses.tick();
            test.assertTrue(foot.combat().senses.rally() == null && foot.combat().senses.danger() != null
                    && foot.getTarget() == null, "Sent rifleman to attack armour");
            test.assertTrue(at.combat().senses.rally() != null && at.getTarget() != null
                    && at.getTarget().getRootVehicle() == hostile, "RPG operator ignored tank contact");
            test.succeed();
        } finally {
            remove(hostile);
            foot.discard();
            at.discard();
            caller.discard();
        }
    }
}
