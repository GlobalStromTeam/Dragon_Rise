package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.Ac130hEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class AirThreatGameTests {
    private static BlockPos field(GameTestHelper test) {
        BlockPos center = test.absolutePos(new BlockPos(11, 7, 11));
        for (int x = -26; x <= 26; x++) for (int z = -26; z <= 26; z++)
            test.getLevel().setBlock(center.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
        return center;
    }

    private static Ac130hEntity support(GameTestHelper test, ServerPlayer p, BlockPos origin) {
        p.setPos(Vec3.atBottomCenterOf(origin));
        var ac = AirSupport.call(p, 24);
        test.assertTrue(ac != null && ac.getLoiterRadius() == 150 && ac.getY() == p.getY() + 150, "Missing native orbit");
        // Keep the flight real but allow the same ground actors to survive for the return-order checks.
        ac.modifyGunData("Bofors", gun -> gun.ammo.set(0));
        ac.getInventory().setStackInSlot(0, net.minecraft.world.item.ItemStack.EMPTY);
        p.setGameMode(GameType.CREATIVE);
        p.setPos(p.position().add(15, 0, 0));
        return ac;
    }

    @GameTest(template = "dr_sbw_floor", batch = "air_shelter_foot", timeoutTicks = 295)
    public static void scatter(GameTestHelper test) {
        var p = AirRaidGameTests.player(test);
        var center = field(test);
        var ac = support(test, p, center);
        var team = new ArrayList<TerroristEntity>();
        for (int i = 0; i < 12; i++) {
            var type = i < 8 ? ModEntities.TERRORIST.get() : i < 10 ? ModEntities.TERRORIST_SNIPER.get()
                    : i == 10 ? ModEntities.TERRORIST_ANTI_TANK.get() : ModEntities.TERRORIST_DRIVER.get();
            var npc = test.spawn(type, 10 + i%4, 7, 10 + i/4);
            BattleOrders.issue(npc, "defend", null, center, 2);
            team.add(npc);
        }
        var aa = test.spawn(ModEntities.TERRORIST_ANTI_AIR.get(), 18, 7, 11);
        var pilot = (PeacekeeperEntity)ac.getNthEntity(0);
        test.assertTrue(aa.disperse == null && team.stream().allMatch(n -> !n.canAttack(pilot)), "Air role mismatch");
        team.get(0).combat().senses.requestHelp(pilot);
        test.assertTrue(team.stream().noneMatch(n -> n.combat().senses.rally() != null), "Aircraft impact issued rally");
        test.runAfterDelay(125, () -> {
            var spots = new HashSet<BlockPos>();
            int separated = 0;
            for (var npc : team) {
                if (npc.disperse.holding()) spots.add(npc.disperse.destination());
                if (npc.distanceToSqr(Vec3.atBottomCenterOf(center)) > 25) separated++;
                test.assertTrue(npc.getTarget() != pilot, "Locked on pilot");
            }
            System.out.println("AIR SCATTER distinct=" + spots.size() + " moved=" + separated + " of " + team.size());
            test.assertTrue(spots.size() >= 9 && separated >= 9, "Infantry failed to disperse");
            AirSupport.dismiss(ac);
        });
        test.runAfterDelay(250, () -> {
            long back = team.stream().filter(n -> n.distanceToSqr(Vec3.atBottomCenterOf(center)) < 16).count();
            System.out.println("AIR RETURN defenders=" + back);
            test.assertTrue(back >= 9 && team.stream().noneMatch(n -> n.disperse.active()), "Defend order did not resume");
            team.forEach(Entity::discard);
            aa.discard();
            AirRaidGameTests.remove(p);
            test.succeed();
        });
    }

    private static PatrolTankEntity tank(GameTestHelper test) {
        var tank = test.spawn(ModEntities.T55A.get(), 11, 7, 11);
        tank.setBodyRotationFromEuler(0, 0, 0);
        tank.setEnergy(tank.getMaxEnergy());
        test.assertTrue(BattleOrders.crew(tank, false), "Cannot board patrol");
        return tank;
    }

    @GameTest(template = "dr_sbw_floor", batch = "air_shelter_roles", timeoutTicks = 150)
    public static void roles(GameTestHelper test) {
        var p = AirRaidGameTests.player(test);
        var center = field(test);
        var soldier = test.spawn(ModEntities.TERRORIST.get(), 11, 7, 11);
        var aa = test.spawn(ModEntities.TERRORIST_ANTI_AIR.get(), 17, 7, 11);
        var helicopter = test.spawn(ModEntities.MI24V.get(), 11, 47, 11);
        test.assertTrue(!AirThreat.nearby(soldier), "Uncrewed aircraft caused alarm");
        var pilot = test.spawn(ModEntities.TERRORIST_PILOT.get(), 11, 47, 11);
        test.assertTrue(helicopter.boardSeat(pilot, 0) && !AirThreat.nearby(soldier), "Friendly aircraft caused alarm");
        pilot.stopRiding();
        pilot.discard();
        test.assertTrue(helicopter.boardSeat(p, 0) && AirThreat.nearby(soldier)
                && !soldier.canAttack(p) && LauncherAttackGoal.targetFor(aa, p) == helicopter,
                "Player helicopter or dedicated AA admission");
        p.stopRiding();
        helicopter.discard();
        aa.discard();
        var ac = support(test, p, center);
        var tank = test.spawn(ModEntities.T55A.get(), 23, 7, 11);
        test.assertTrue(tank.boardSeat(p, 0), "Cannot board player tank");
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (x != 0 || z != 0)
            for (int y = 0; y < 3; y++)
                test.getLevel().setBlock(center.offset(x, y, z), Blocks.STONE.defaultBlockState(), 2);
        test.runAfterDelay(75, () -> {
            test.assertTrue(AirThreat.nearby(soldier) && !soldier.disperse.active()
                    && soldier.distanceToSqr(Vec3.atBottomCenterOf(center)) < 1, "Unreachable route retained");
            test.assertTrue(tank.getActiveDriver() == p && tank.getEnergy() == 0 && !tank.forwardInputDown(),
                    "Forced player tank AI or supplied ordinary tank");
            AirSupport.dismiss(ac);
            p.stopRiding();
            tank.discard();
            soldier.discard();
            AirRaidGameTests.remove(p);
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "air_shelter_drive", timeoutTicks = 435)
    public static void park(GameTestHelper test) {
        var p = AirRaidGameTests.player(test);
        var center = field(test);
        var ac = support(test, p, center);
        for (int x = -5; x <= 5; x++) for (int z = 7; z <= 22; z++)
            test.getLevel().setBlock(center.offset(x, 5, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
        var tank = tank(test);
        var driver = (TerroristEntity)tank.getActiveDriver();
        BattleOrders.issue(driver, "defend", null, center.north(14), 2);
        test.runAfterDelay(200, () -> {
            var point = BlockPos.containing(tank.getX(), Math.round(tank.getY()), tank.getZ());
            System.out.println("AIR PARK delta=" + tank.position().subtract(Vec3.atBottomCenterOf(center)));
            test.assertTrue(TankShelter.covered(tank.level(), point) && tank.getActiveDriver() == driver,
                    "Did not enter real roof");
            AirSupport.dismiss(ac);
        });
        test.runAfterDelay(395, () -> {
            System.out.println("AIR DRIVE RETURN delta=" + tank.position().subtract(Vec3.atBottomCenterOf(center)));
            test.assertTrue(tank.getZ() < center.getZ() + 4, "Driver stayed under roof after departure");
            for (var crew : tank.getPassengers()) crew.discard();
            tank.discard();
            AirRaidGameTests.remove(p);
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "air_shelter_blocked", timeoutTicks = 220)
    public static void blocked(GameTestHelper test) {
        var p = AirRaidGameTests.player(test);
        var center = field(test);
        var ac = support(test, p, center);
        var level = test.getLevel();
        for (int x = -6; x <= 6; x++) for (int z = 8; z <= 21; z++) {
            level.setBlock(center.offset(x, 5, z), Blocks.STONE.defaultBlockState(), 2);
            if (Math.abs(x) == 6 || z == 21 || z == 8 && Math.abs(x) > 1)
                for (int y = 0; y < 5; y++) level.setBlock(center.offset(x, y, z), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(center.offset(x+16, 3, z), Blocks.STONE.defaultBlockState(), 2);
        }
        var tank = tank(test);
        var driver = (TerroristEntity)tank.getActiveDriver();
        test.assertTrue(TankShelter.find(tank) == null, "Accepted narrow entrance or low ceiling");
        BattleOrders.issue(driver, "defend", null, center.north(16), 2);
        test.runAfterDelay(155, () -> {
            System.out.println("AIR NO ROOF delta=" + tank.position().subtract(Vec3.atBottomCenterOf(center)));
            test.assertTrue(tank.getZ() < center.getZ()-3, "No-roof fallback blocked normal driving");
            for (var crew : tank.getPassengers()) crew.discard();
            tank.discard();
            AirSupport.dismiss(ac);
            AirRaidGameTests.remove(p);
            test.succeed();
        });
    }
}
