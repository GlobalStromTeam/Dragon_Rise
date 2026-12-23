package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class RaidPursuitGameTests {
    private static BlockPos field(GameTestHelper test, ServerPlayer p) {
        var origin = test.absolutePos(new BlockPos(11, 8, 11));
        for (int x = -22; x <= 22; x++) for (int z = -14; z <= 61; z++)
            test.getLevel().setBlock(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
        for (int x = -4; x <= 4; x++) for (int y = 0; y <= 4; y++)
            test.getLevel().setBlock(origin.offset(x, y, 15), Blocks.STONE.defaultBlockState(), 2);
        p.setGameMode(GameType.SURVIVAL);
        p.setPos(Vec3.atBottomCenterOf(origin.south(55)));
        return origin;
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_foot", timeoutTicks = 270)
    public static void wall(GameTestHelper test) {
        var p = AirRaidGameTests.player(test);
        var origin = field(test, p);
        var first = test.spawn(ModEntities.TERRORIST.get(), 11, 8, 11);
        test.assertTrue(!BattleOrders.directed(first) && BattleOrders.destination(first) == null, "Ordinary NPC redirected");
        first.addTag("dr_def_unit");
        test.assertTrue(BattleOrders.issue(first, "attack", p, null, 0), "Missing initial order");
        var state = new Object() { int tick, rounds; TerroristEntity extra; boolean seen, other; };
        test.onEachTick(() -> {
            int t = ++state.tick;
            if (t == 6) state.rounds = MobGunData.from(first).gunData().ammo.get();
            if (t == 18) {
                test.assertTrue(!CombatSenses.clear(first, first.getEyePosition(), p.getEyePosition())
                        && first.getTarget() == null && state.rounds == MobGunData.from(first).gunData().ammo.get(),
                        "Infantry engaged through wall " + first.position() + " target=" + first.getTarget()
                                + " ammo=" + state.rounds + "/" + MobGunData.from(first).gunData().ammo.get());
                state.extra = test.spawn(ModEntities.TERRORIST.get(), 12, 8, 11);
                state.extra.addTag("dr_danger_raid");
            }
            state.seen |= first.getTarget() == p;
            state.other |= state.extra != null && state.extra.getTarget() == p;
            if (t < 230 && !(state.seen && state.other && p.getHealth() < 1000)) return;
            System.out.println("RAID FOOT t=" + t + " origin=" + origin + " first=" + first.position()
                    + " extra=" + state.extra.position() + " seen=" + state.seen + "/" + state.other + " HP=" + p.getHealth());
            boolean approached = state.seen && state.other && p.getHealth() < 1000 && first.distanceTo(p) < 51
                    && state.extra.distanceTo(p) < 51;
            first.discard();
            state.extra.discard();
            AirRaidGameTests.remove(p);
            test.assertTrue(approached, "Initial wave/reinforcement failed to approach and engage");
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_tank", timeoutTicks = 395)
    public static void tank(GameTestHelper test) {
        var p = AirRaidGameTests.player(test);
        var origin = field(test, p);
        var tank = test.spawn(ModEntities.T55A.get(), 11, 8, 11);
        tank.setBodyRotationFromEuler(0, 0, 0);
        tank.setEnergy(tank.getMaxEnergy());
        tank.addTag("dr_danger_raid");
        test.assertTrue(BattleOrders.crew(tank, false), "No crew");
        var driver = (TerroristEntity)tank.getNthEntity(0);
        var gunner = (TerroristEntity)tank.getNthEntity(1);
        var state = new Object() { int tick, coax, station; boolean seen; };
        test.onEachTick(() -> {
            int t = ++state.tick;
            if (t == 8) {
                state.coax = tank.getAmmoCount("MachineGun");
                state.station = tank.getAmmoCount(TankGunnerGoal.WEAPON);
            }
            if (t == 26) {
                test.assertTrue(driver.getTarget() == null && gunner.getTarget() == null
                        && state.coax == tank.getAmmoCount("MachineGun")
                        && state.station == tank.getAmmoCount(TankGunnerGoal.WEAPON), "Tank engaged through wall");
            }
            state.seen |= driver.getTarget() == p || gunner.getTarget() == p;
            if (t < 365 && !(state.seen && p.getHealth() < 1000 && tank.distanceTo(p) < 51)) return;
            System.out.println("RAID TANK t=" + t + " origin=" + origin + " pos=" + tank.position() + " seen=" + state.seen + " HP=" + p.getHealth());
            boolean engaged = state.seen && p.getHealth() < 1000 && tank.distanceTo(p) < 51;
            TankCrewGameTests.remove(tank);
            AirRaidGameTests.remove(p);
            test.assertTrue(engaged, "Tank failed to approach and engage");
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_retry", timeoutTicks = 235)
    public static void retry(GameTestHelper test) {
        var p = AirRaidGameTests.player(test);
        var origin = field(test, p);
        p.setPos(Vec3.atBottomCenterOf(origin.south(60)));
        var npc = test.spawn(ModEntities.TERRORIST_ANTI_TANK.get(), 11, 8, 11);
        npc.addTag("dr_def_unit");
        // A missed enlistment order must not leave a late reinforcement in its spawn cell forever.
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (x != 0 || z != 0)
            for (int y = 0; y < 3; y++)
                test.getLevel().setBlock(origin.offset(x, y, z), Blocks.STONE.defaultBlockState(), 2);
        test.runAfterDelay(94, () -> {
            test.assertTrue(npc.distanceTo(p) > 59 && npc.getTarget() == null, "Escaped through solid blocks");
            for (int y = 0; y < 3; y++)
                test.getLevel().setBlock(origin.south().above(y), Blocks.AIR.defaultBlockState(), 2);
        });
        test.runAfterDelay(215, () -> {
            System.out.println("RAID RETRY initial=60 remaining=" + npc.distanceTo(p));
            boolean retried = npc.distanceTo(p) < 51 && npc.getTarget() == null;
            npc.discard();
            AirRaidGameTests.remove(p);
            test.assertTrue(retried, "No retry, or invalid launcher lock");
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_players", timeoutTicks = 50)
    public static void players(GameTestHelper test) {
        var p = AirRaidGameTests.player(test);
        var origin = field(test, p);
        var next = AirRaidGameTests.player(test);
        next.setGameMode(GameType.SURVIVAL);
        next.setPos(Vec3.atBottomCenterOf(origin.south(51).east(3)));
        var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 8, 11);
        npc.addTag("dr_danger_raid");
        BattleOrders.issue(npc, "attack", p, null, 0);
        test.assertTrue(p.position().equals(BattleOrders.destination(npc)), "Ignored original player");
        p.setGameMode(GameType.CREATIVE);
        test.assertTrue(next.position().equals(BattleOrders.destination(npc)), "Pursuing creative");
        p.setGameMode(GameType.SPECTATOR);
        next.setHealth(0);
        test.assertTrue(npc.position().equals(BattleOrders.destination(npc)), "Pursuing dead player or spectator");
        p.setGameMode(GameType.SURVIVAL);
        test.runAfterDelay(25, () -> {
            test.assertTrue(p.position().equals(BattleOrders.destination(npc)), "Failed to reacquire");
            AirRaidGameTests.remove(p);
            test.assertTrue(npc.position().equals(BattleOrders.destination(npc)), "Stale disconnected player");
            npc.discard();
            AirRaidGameTests.remove(next);
            System.out.println("RAID PLAYERS creative/spectator/death/reacquisition/removal ok");
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_air", timeoutTicks = 260)
    public static void airPriority(GameTestHelper test) {
        var p = AirRaidGameTests.player(test);
        var origin = field(test, p);
        // Even a lateral scatter can uncover the player around the first wall. Keep the player
        // hidden from all such positions so resuming combat really does require movement.
        for (int x = -21; x <= 21; x++) for (int y = 0; y <= 4; y++)
            test.getLevel().setBlock(origin.offset(x, y, 30), Blocks.STONE.defaultBlockState(), 2);
        var ac = AirSupport.call(p, 24);
        test.assertTrue(ac != null, "No aircraft");
        ac.modifyGunData("Bofors", gun -> gun.ammo.set(0));
        ac.getInventory().setStackInSlot(0, net.minecraft.world.item.ItemStack.EMPTY);
        var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 8, 11);
        npc.addTag("dr_def_unit");
        BattleOrders.issue(npc, "attack", p, null, 0);
        test.runAfterDelay(95, () -> {
            test.assertTrue(npc.disperse.active() && npc.distanceTo(p) > 39, "Raid overrode dispersal");
            AirSupport.dismiss(ac);
        });
        test.runAfterDelay(235, () -> {
            System.out.println("RAID AIR origin=" + origin + " pos=" + npc.position() + " distance=" + npc.distanceTo(p)
                    + " alive=" + npc.isAlive() + " target=" + npc.getTarget() + " active=" + npc.disperse.active());
            boolean resumed = npc.isAlive() && !npc.disperse.active() && npc.distanceTo(p) < 49;
            npc.discard();
            AirRaidGameTests.remove(p);
            test.assertTrue(resumed, "Raid failed to resume after dispersal");
            test.succeed();
        });
    }
}
