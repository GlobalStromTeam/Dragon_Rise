package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.mojang.authlib.GameProfile;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import com.redabysslucia.dragonrise_reforge.raid.VillageRaids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CommandBlock;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class BattleCommandGameTests {
    private static int run(GameTestHelper test, String command) {
        var level = test.getLevel();
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(2)
                .withPosition(test.absolutePos(new BlockPos(10, 3, 10)).getCenter()).withSuppressedOutput();
        return level.getServer().getCommands().performPrefixedCommand(source, command);
    }

    private static int score(GameTestHelper test, String holder, String name) {
        var board = test.getLevel().getScoreboard();
        test.assertTrue(board.hasPlayerScore(holder, board.getObjective(name)), "No score for " + holder + " on " + name);
        return board.getOrCreatePlayerScore(holder, board.getObjective(name)).getScore();
    }

    private static void enable(GameTestHelper test, String... names) {
        for (var name : names)
            test.assertTrue(run(test, "scoreboard objectives add " + name + " dummy") > 0, "Objective in use: " + name);
    }

    private static void disable(GameTestHelper test, String... names) {
        for (var name : names) run(test, "scoreboard objectives remove " + name);
    }

    private static void block(GameTestHelper test, int x, String cmd) {
        var pos = new BlockPos(x, 3, 3);
        var type = x == 2 ? Blocks.COMMAND_BLOCK : Blocks.CHAIN_COMMAND_BLOCK;
        test.setBlock(pos, type.defaultBlockState().setValue(CommandBlock.FACING, Direction.EAST)
                .setValue(CommandBlock.CONDITIONAL, x != 2));
        var block = (CommandBlockEntity)test.getLevel().getBlockEntity(test.absolutePos(pos));
        block.getCommandBlock().setCommand(cmd);
        if (x != 2) block.setAutomatic(true);
    }

    @GameTest(template = "dr_sbw_floor", batch = "dr_p0_presets", setupTicks = 10, timeoutTicks = 45)
    public static void redstoneChain(GameTestHelper test) {
        enable(test, "p0_result", "dr_alert");
        block(test, 2, "dr spawn squad infantry ~8 ~ ~7");
        block(test, 3, "execute store result score #count p0_result run dr ai hold @e[tag=dr_infantry,distance=..18]");
        block(test, 4, "tag @e[tag=dr_hold,distance=..18] add p0_chain");
        test.pulseRedstone(new BlockPos(1, 3, 3), 3);
        test.runAfterDelay(12, () -> {
            var mobs = test.getLevel().getEntitiesOfClass(TerroristEntity.class,
                    new AABB(test.absolutePos(new BlockPos(10, 3, 10))).inflate(8));
            test.assertTrue(mobs.size() == 4 && score(test, "#count", "p0_result") == 4, "Impulse/chain did not spawn four");
            for (var mob : mobs) {
                test.assertTrue(mob.getTags().contains("p0_chain") && mob.getTags().contains("dr_mission")
                        && score(test, mob.getScoreboardName(), "dr_alert") == 0, "Chain/tag/alert mismatch");
                mob.discard();
            }
            disable(test, "p0_result", "dr_alert");
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "dr_p0_orders", setupTicks = 10)
    public static void teamsAndOrders(GameTestHelper test) {
        // Keep this instant sensor test outside every neighbouring fixture's combat radius.
        var left = test.spawn(ModEntities.PEACEKEEPERS.get(PeacekeeperEntity.Uniform.CHINA).get(), 5, 218, 5);
        var right = test.spawn(ModEntities.PEACEKEEPERS.get(PeacekeeperEntity.Uniform.FRANCE).get(), 13, 218, 5);
        var ally = test.spawn(ModEntities.TERRORIST.get(), 8, 218, 5);
        var zombie = test.spawn(EntityType.ZOMBIE, 5, 218, 10);
        left.addTag("p0_left");
        right.addTag("p0_right");
        ally.addTag("p0_ally");
        zombie.addTag("p0_z");
        run(test, "team add dr_red");
        run(test, "team add dr_blue");
        test.assertTrue(run(test, "team join dr_red @e[tag=p0_left]") == 1, "No red peacekeeper selected");
        test.assertTrue(run(test, "team join dr_red @e[tag=p0_ally]") == 1, "No red infantry selected");
        test.assertTrue(run(test, "team join dr_blue @e[tag=p0_right]") == 1, "No blue peacekeeper selected");
        test.assertTrue(!left.canAttack(ally) && !ally.canAttack(left) && left.canAttack(right), "Teams did not override uniforms");
        test.assertTrue(FireLanes.blocked(left, left.getEyePosition(), right.getEyePosition(), 0), "Friendly lane open");
        ally.discard();
        var senses = left.combat().senses;
        senses.tick();
        test.assertTrue(left.getTarget() == right, "Opposing peacekeeper ignored");
        run(test, "team join dr_red @e[tag=p0_right]");
        senses.tick();
        test.assertTrue(left.getTarget() == null && !left.canAttack(right), "Still targeting new ally");
        test.assertTrue(run(test, "dr ai attack @e[tag=p0_left] @e[tag=p0_right,limit=1]") == 0, "Accepted friendly target");
        test.assertTrue(run(test, "dr ai attack @e[tag=p0_left] @e[tag=p0_z,limit=1]") == 1, "Attack rejected");
        senses.tick();
        test.assertTrue(left.getTarget() == zombie, "Ordered enemy ignored");
        run(test, "dr ai ceasefire @e[tag=p0_left]");
        senses.tick();
        test.assertTrue(left.getTarget() == null && !left.canAttack(zombie), "Ceasefire ignored");
        test.assertTrue(run(test, "dr ai aggressive @e[tag=p0_left]") == 1, "Aggressive mode rejected");
        test.assertTrue(left.canAttack(zombie), "Aggressive mode did not permit zombie");
        senses.tick();
        test.assertTrue(left.getTarget() == zombie, "Aggressive mode target=" + left.getTarget()
                + " danger=" + senses.danger() + " zombie=" + zombie + " visible=" + left.hasLineOfSight(zombie));
        run(test, "dr ai follow @e[tag=p0_left] @e[tag=p0_right,limit=1]");
        test.assertTrue(right.position().equals(BattleOrders.destination(left)), "Follow target missing");
        run(test, "dr ai defend @e[tag=p0_left] ~ ~ ~ 2");
        test.assertTrue(BattleOrders.destination(left) != null, "Guard point missing");
        run(test, "dr ai resume @e[tag=p0_left]");
        test.assertTrue(!BattleOrders.directed(left) && !left.canAttack(zombie), "Resume did not clear order");
        run(test, "team remove dr_red");
        run(test, "team remove dr_blue");
        left.discard();
        right.discard();
        zombie.discard();
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "dr_p0_vehicle", setupTicks = 10, timeoutTicks = 50)
    public static void vehicleSelectors(GameTestHelper test) {
        enable(test, "dr_vehicle_hp", "dr_ammo", "dr_seat", "dr_in_vehicle", "dr_supply", "dr_destroyed", "p0_vehicle");
        var tank = test.spawn(ModEntities.T55A.get(), 11, 3, 11);
        tank.addTag("p0_car");
        tank.addTag("dr_watch.bridge");
        tank.setHealth(tank.getMaxHealth() / 2);
        String selector = "@e[tag=p0_car,limit=1]";
        run(test, "execute store result score #hp p0_vehicle run dr vehicle health " + selector);
        test.assertTrue(score(test, "#hp", "p0_vehicle") == (int)Math.ceil(tank.getHealth()), "Health result mismatch");
        test.assertTrue(run(test, "dr vehicle repair " + selector) == 1 && tank.getHealth() == tank.getMaxHealth(), "Repair failed");
        run(test, "dr vehicle lock " + selector + " true");
        test.assertTrue(tank.getLocked() && run(test, "dr vehicle crew " + selector + " terrorist") == 0, "Locked car boarded");
        run(test, "dr vehicle lock " + selector + " false");
        test.assertTrue(run(test, "dr vehicle crew " + selector + " terrorist") == 1 && tank.getPassengers().size() == 2, "Crew failed");
        test.assertTrue(run(test, "dr vehicle crew " + selector + " terrorist") == 0, "Crew duplicated");
        test.assertTrue(run(test, "dr vehicle resupply " + selector) == 1, "No ammunition supplied");
        test.assertTrue(score(test, tank.getScoreboardName(), "dr_supply") == 1, "Resupply not counted");
        run(test, "team add dr_hull");
        run(test, "team join dr_hull " + selector);
        var driver = (TerroristEntity)tank.getActiveDriver();
        test.assertTrue(BattleOrders.team(driver) == tank.getTeam() && tank.getTeam() != null, "Crew ignored vehicle team");
        var foot = test.spawn(ModEntities.PEACEKEEPERS.get(PeacekeeperEntity.Uniform.CHINA).get(), 4, 3, 4);
        driver.addTag("p0_uniform");
        foot.addTag("p0_uniform");
        run(test, "team add dr_foot");
        test.assertTrue(run(test, "team join dr_foot @e[tag=p0_uniform]") == 2, "Personal teams not applied");
        test.assertTrue(driver.canAttack(foot) && foot.canAttack(driver), "Personal teams overrode opposing hull");
        run(test, "team join dr_foot " + selector);
        test.assertTrue(!driver.canAttack(foot) && !foot.canAttack(driver), "Friendly hull still under attack");
        foot.discard();
        run(test, "team remove dr_foot");
        tank.addTag("dr_infinite_ammo");
        test.assertTrue(tank.getGunData("Cannon").hasInfiniteBackupAmmo(tank), "Ammo tag ignored");
        tank.removeTag("dr_infinite_ammo");
        test.assertTrue(!tank.getGunData("Cannon").hasInfiniteBackupAmmo(tank), "Ammo tag leaked");
        test.runAfterDelay(10, () -> {
            test.assertTrue(score(test, driver.getScoreboardName(), "dr_in_vehicle") == 1
                    && score(test, driver.getScoreboardName(), "dr_seat") == 0, "Seat not published");
            test.assertTrue(score(test, tank.getScoreboardName(), "dr_vehicle_hp") > 0, "Vehicle HP missing");
            test.assertTrue(run(test, "dr vehicle ammo " + selector) == tank.getAmmoCount(0), "Ammo query mismatch");
            run(test, "team remove dr_hull");
            for (var passenger : tank.getPassengers()) passenger.discard();
            tank.discard();
            var sb = test.getLevel().getScoreboard();
            test.assertTrue(!sb.hasPlayerScore("#bridge", sb.getObjective("dr_destroyed")), "Discard counted as destruction");
            disable(test, "dr_vehicle_hp", "dr_ammo", "dr_seat", "dr_in_vehicle", "dr_supply", "dr_destroyed", "p0_vehicle");
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "dr_p0_run", setupTicks = 10, timeoutTicks = 100)
    public static void followAndHold(GameTestHelper test) {
        var level = test.getLevel();
        for (int x = 1; x <= 20; x++) for (int z = 1; z <= 20; z++) test.setBlock(x, 1, z, Blocks.STONE);
        var mob = test.spawn(ModEntities.TERRORIST.get(), 4, 2, 4);
        var lead = test.spawn(EntityType.MARKER, 4, 2, 17);
        mob.addTag("p0_follower");
        lead.addTag("p0_lead");
        double start = mob.getZ();
        var source = level.getServer().createCommandSourceStack().withPermission(0).withSuppressedOutput();
        test.assertTrue(level.getServer().getCommands().performPrefixedCommand(source, "dr ai hold @e[tag=p0_follower]") == 0,
                "Non-op changed orders");
        test.assertTrue(run(test, "dr ai follow @e[tag=p0_follower] @e[tag=p0_lead,limit=1]") == 1, "Follow rejected");
        test.startSequence().thenExecuteAfter(40, () -> {
            test.assertTrue(mob.getZ() > start + 2, "Follower did not move");
            run(test, "tag @e[tag=p0_follower] add dr_hold");
            lead.setPos(lead.position().add(12, 0, 1));
        }).thenExecuteAfter(10, () -> {
            mob.getPersistentData().putDouble("CheckX", mob.getX());
            mob.getPersistentData().putDouble("CheckZ", mob.getZ());
        }).thenExecuteAfter(25, () -> {
            test.assertTrue(Math.abs(mob.getX() - mob.getPersistentData().getDouble("CheckX")) < .25
                    && Math.abs(mob.getZ() - mob.getPersistentData().getDouble("CheckZ")) < .25, "Hold drifted");
            lead.discard();
            mob.discard();
        }).thenSucceed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "dr_p0_presets", setupTicks = 10)
    public static void callablePresets(GameTestHelper test) {
        var level = test.getLevel();
        var area = new AABB(test.absolutePos(new BlockPos(10, 3, 10))).inflate(22);
        for (String name : new String[]{"anti_tank", "convoy", "reinforcements"}) {
            String kind = name.equals("anti_tank") ? "squad" : "vehicle";
            test.assertTrue(run(test, "dr spawn " + kind + " " + name + " ~ ~ ~") > 0, "Preset missing " + name);
            var cars = level.getEntitiesOfClass(com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity.class, area);
            var units = level.getEntitiesOfClass(TerroristEntity.class, area);
            int vehicles = name.equals("convoy") ? 3 : name.equals("reinforcements") ? 1 : 0;
            test.assertTrue(cars.size() == vehicles && units.size() == (vehicles == 1 ? 5 : 4),
                    name + " vehicles=" + cars.size() + " crew=" + units.size());
            for (var unit : units) unit.discard();
            for (var car : cars) car.discard();
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "dr_p0_raid", setupTicks = 10)
    public static void manualRaid(GameTestHelper test) {
        // The test floor is underground. The raid looks for open ground on the surface.
        var level = test.getLevel();
        var origin = test.absolutePos(new BlockPos(10, 217, 10));
        for (int x = 1; x <= 20; x++) for (int z = 1; z <= 20; z++) test.setBlock(x, 216, z, Blocks.STONE);
        try {
            test.assertTrue(run(test, "dr raid start ~ ~214 ~ 2") == 1, "Controlled raid not started at " + origin
                    + " surface=" + level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    origin.getX(), origin.getZ()) + " chunk=" + level.hasChunkAt(origin));
            test.assertTrue(run(test, "dr raid start ~ ~214 ~ 2") == 0, "Duplicate raid allowed");
            test.assertTrue(run(test, "dr raid stop ~ ~214 ~") == 1 && run(test, "dr raid stop ~ ~214 ~") == 0,
                    "Stop is not scoped");
        } finally {
            for (int x = 1; x <= 20; x++) for (int z = 1; z <= 20; z++) test.setBlock(x, 216, z, Blocks.AIR);
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "dr_p0_events", setupTicks = 10, timeoutTicks = 60)
    public static void destructionAndKills(GameTestHelper test) {
        enable(test, "dr_kills", "dr_npc_kills", "dr_deaths", "dr_damage", "dr_destroyed", "dr_vehicle_kills");
        var level = test.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "DrTester"));
        new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        player.setPos(test.absolutePos(new BlockPos(2, 3, 2)).getCenter());
        level.addNewPlayer(player);
        var mob = test.spawn(ModEntities.TERRORIST.get(), 4, 3, 4);
        mob.addTag("dr_watch.alpha");
        mob.addTag("dr_mission");
        mob.addTag("dr_no_drop");
        mob.addTag("dr_infinite_ammo");
        test.assertTrue(MobGunData.from(mob).gunData().hasInfiniteBackupAmmo(mob), "NPC infinite supply ignored");
        mob.hurt(level.damageSources().playerAttack(player), 200);
        test.assertTrue(score(test, "DrTester", "dr_kills") == 1 && score(test, "DrTester", "dr_npc_kills") == 1
                && score(test, "#alpha", "dr_deaths") == 1 && score(test, "DrTester", "dr_damage") > 0,
                "Death counters wrong");
        test.assertTrue(!player.hasEffect(VillageRaids.OMEN.get()), "Mission leaked omen");
        var tank = test.spawn(ModEntities.T55A.get(), 16, 3, 16);
        tank.addTag("dr_watch.bridge");
        tank.addTag("dr_no_drop");
        tank.onHurt(tank.getMaxHealth() + 1, player, true);
        test.runAfterDelay(8, () -> {
            try {
                test.assertTrue(score(test, "#bridge", "dr_destroyed") == 1, "Wrong wreck count");
                test.assertTrue(score(test, "DrTester", "dr_vehicle_kills") == 1, "Wrong player credit");
            } finally {
                tank.discard();
                level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
                disable(test, "dr_kills", "dr_npc_kills", "dr_deaths", "dr_damage", "dr_destroyed", "dr_vehicle_kills");
            }
            test.succeed();
        });
    }
}
