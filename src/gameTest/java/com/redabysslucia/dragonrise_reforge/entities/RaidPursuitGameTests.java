package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.projectile.ProjectileEntity;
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
public final class RaidPursuitGameTests {
    private static AirRaidGameTests.TestField field(GameTestHelper test) {
        var field = new AirRaidGameTests.TestField(test, new BlockPos(11, 8, 11));
        field.fill(-22, -1, -14, 22, -1, 61, Blocks.STONE);
        field.fill(-4, 0, 15, 4, 4, 15, Blocks.STONE);
        field.player.setPos(Vec3.atBottomCenterOf(field.origin.south(55)));
        return field;
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_foot", timeoutTicks = 525)
    public static void wall(GameTestHelper test) {
        GroundPursuitWallGameTests.approach(test, false, 230);
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_tank", timeoutTicks = 665)
    public static void tank(GameTestHelper test) {
        var field = field(test);
        AirRaidGameTests.onLoadedRange(test, field.origin.west(12), field.origin.east(12).south(55),
                field::close, () -> tankTrial(field));
    }

    private static Runnable tankTrial(AirRaidGameTests.TestField field) {
        var test = field.test;
        var p = field.player;
        var origin = field.origin;
        var tank = test.spawn(ModEntities.T55A.get(), 11, 8, 11);
        tank.setBodyRotationFromEuler(0, 0, 0);
        // Exercise the same empty mission hull as the defense wave, including fuel.
        tank.setEnergy(0);
        tank.addTag("dr_danger_raid");
        test.assertTrue(BattleOrders.crew(tank, false), "No crew");
        var driver = (TerroristEntity)tank.getNthEntity(0);
        var gunner = (TerroristEntity)tank.getNthEntity(1);
        var state = new Object() { int tick, coax, station, seen, shot, hit; };
        return () -> {
            int t = ++state.tick;
            if (t == 8) {
                state.coax = tank.getAmmoCount("MachineGun");
                state.station = tank.getAmmoCount(TankGunnerGoal.WEAPON);
                test.assertTrue(tank.getEnergy() > 0 && state.coax > 0 && state.station > 0,
                        "Mission crew did not receive fuel and belts");
            }
            if (t == 26) {
                test.assertTrue(driver.getTarget() == null && gunner.getTarget() == null
                        && state.coax == tank.getAmmoCount("MachineGun")
                        && state.station == tank.getAmmoCount(TankGunnerGoal.WEAPON), "Tank engaged through wall");
            }
            if (state.seen == 0 && (driver.getTarget() == p || gunner.getTarget() == p)) state.seen = t;
            int coax = state.coax - tank.getAmmoCount("MachineGun");
            int station = state.station - tank.getAmmoCount(TankGunnerGoal.WEAPON);
            if (state.shot == 0 && (coax > 0 || station > 0)) state.shot = t;
            if (state.hit == 0 && p.getHealth() < p.getMaxHealth() && p.getLastDamageSource() != null
                    && p.getLastDamageSource().getDirectEntity() instanceof ProjectileEntity round
                    && round.getOwner() != null && round.getOwner().getRootVehicle() == tank) state.hit = t;
            boolean engaged = state.seen > 26 && state.shot >= state.seen && state.hit >= state.shot && tank.distanceTo(p) < 51;
            if (t < 365 && !engaged) return;
            System.out.println("RAID TANK t=" + t + " origin=" + origin + " pos=" + tank.position()
                    + " seen=" + state.seen + " shot=" + state.shot + " hit=" + state.hit
                    + " spent=" + coax + "/" + station + " HP=" + p.getHealth());
            TankCrewGameTests.remove(tank);
            field.close();
            test.assertTrue(engaged, "Tank failed to approach and engage");
            test.succeed();
        };
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_supply")
    public static void missionLoad(GameTestHelper test) {
        var tank = test.spawn(ModEntities.T55A.get(), 11, 3, 11);
        var player = AirRaidGameTests.player(test);
        try {
            tank.setEnergy(0);
            test.assertTrue(BattleOrders.crew(tank, false), "No crew");
            tank.prepareMissionLoad();
            test.assertTrue(tank.getEnergy() == 0 && tank.getAmmoCount("MachineGun") == 0
                    && tank.getAmmoCount(TankGunnerGoal.WEAPON) == 0, "Crew provisioned an ordinary tank");
            tank.addTag("dr_danger_raid");
            tank.addTag("dr_un_patrol");
            tank.prepareMissionLoad();
            test.assertTrue(tank.getEnergy() == 0 && tank.getAmmoCount("MachineGun") == 0
                    && tank.getAmmoCount(TankGunnerGoal.WEAPON) == 0, "Provisioned a peacekeeper patrol");
            tank.removeTag("dr_un_patrol");
            for (var marker : new String[]{"dr_tank_service", "dr_tank_primed", "dr_tank_captured"}) {
                tank.getPersistentData().putBoolean(marker, true);
                tank.prepareMissionLoad();
                test.assertTrue(tank.getEnergy() == 0 && tank.getAmmoCount("MachineGun") == 0
                        && tank.getAmmoCount(TankGunnerGoal.WEAPON) == 0, "Ignored " + marker);
                tank.getPersistentData().remove(marker);
            }
            tank.modifyGunData("MachineGun", g -> g.ammo.set(17));
            tank.prepareMissionLoad();
            test.assertTrue(tank.getAmmoCount("MachineGun") == 17 && tank.getAmmoCount(TankGunnerGoal.WEAPON) == 192
                    && tank.getEnergy() > 0 && tank.getAmmoCount("Cannon") == 0
                    && !tank.getGunData(TankGunnerGoal.WEAPON).hasInfiniteBackupAmmo(tank), "Incorrect initial load");
            tank.modifyGunData(TankGunnerGoal.WEAPON, g -> g.ammo.set(3));
            tank.modifyGunData("MachineGun", g -> g.ammo.set(0));
            tank.prepareMissionLoad();
            test.assertTrue(tank.getAmmoCount(TankGunnerGoal.WEAPON) == 3 && tank.getAmmoCount("MachineGun") == 0,
                    "Reissued a belt");
            tank.modifyGunData("MachineGun", g -> g.ammo.set(17));
            tank.getNthEntity(0).discard();
            test.assertTrue(tank.getAmmoCount(TankGunnerGoal.WEAPON) == 3 && tank.getEnergy() > 0,
                    "Removed supplies while the gunner was still aboard");
            test.assertTrue(tank.boardSeat(player, 0), "Failed to take over the driver's seat");
            test.assertTrue(tank.getEnergy() == 0 && tank.getAmmoCount(TankGunnerGoal.WEAPON) == 0
                    && tank.getAmmoCount("MachineGun") == 17 && tank.getPersistentData().getBoolean("dr_tank_captured"),
                    "Takeover leaked or removed supplies");
            player.stopRiding();
            tank.getNthEntity(1).discard();
            test.assertTrue(BattleOrders.crew(tank, false), "Failed to re-crew");
            tank.prepareMissionLoad();
            test.assertTrue(tank.getEnergy() == 0 && tank.getAmmoCount(TankGunnerGoal.WEAPON) == 0,
                    "Re-boarding issued a new load");
            test.succeed();
        } finally {
            AirRaidGameTests.remove(player);
            TankCrewGameTests.remove(tank);
        }
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_takeover", timeoutTicks = 60)
    public static void missionTakeover(GameTestHelper test) {
        var tank = test.spawn(ModEntities.T55A.get(), 11, 3, 11);
        var player = AirRaidGameTests.player(test);
        player.setGameMode(GameType.CREATIVE);
        tank.addTag("dr_def_owned");
        tank.setEnergy(0);
        test.assertTrue(BattleOrders.crew(tank, false), "Missing crew");
        var driver = tank.getNthEntity(0);
        var gunner = tank.getNthEntity(1);
        boolean kubejs = net.minecraftforge.fml.ModList.get().isLoaded("kubejs");
        boolean script = kubejs && java.nio.file.Files.isRegularFile(
                java.nio.file.Path.of("kubejs/server_scripts/dr_enemy_tanks.js"));
        test.runAfterDelay(10, () -> {
            int coax = tank.getAmmoCount("MachineGun"), station = tank.getAmmoCount(TankGunnerGoal.WEAPON);
            System.out.println("RAID SUPPLY script=" + script + " kubejs=" + kubejs + " belts=" + coax + "/" + station);
            test.assertTrue(tank.getEnergy() > 0 && coax == (script ? 2600 : 256) && station == (script ? 600 : 192)
                    && tank.getGunData("MachineGun").hasInfiniteBackupAmmo(tank) == script
                    && tank.getPersistentData().contains("DragonRiseMissionLoad") != script, "Incorrect supplier");
            driver.discard();
            test.assertTrue(tank.boardSeat(player, 0), "Cannot take over the tank");
        });
        test.runAfterDelay(16, () -> {
            test.assertTrue(tank.getEnergy() == 0 && tank.getAmmoCount("MachineGun") == 0
                    && tank.getAmmoCount(TankGunnerGoal.WEAPON) == 0 && tank.getAmmoCount("Cannon") == 0,
                    "Supplies survived capture");
            player.stopRiding();
            gunner.discard();
            test.assertTrue(BattleOrders.crew(tank, false), "Cannot re-crew the tank");
        });
        test.runAfterDelay(26, () -> {
            boolean empty = tank.getEnergy() == 0 && tank.getAmmoCount("MachineGun") == 0
                    && tank.getAmmoCount(TankGunnerGoal.WEAPON) == 0
                    && !tank.getGunData("MachineGun").hasInfiniteBackupAmmo(tank);
            TankCrewGameTests.remove(tank);
            AirRaidGameTests.remove(player);
            test.assertTrue(empty, "Supplies returned after re-boarding");
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_early_capture")
    public static void captureBeforeLoad(GameTestHelper test) {
        var tank = test.spawn(ModEntities.T55A.get(), 11, 3, 11);
        var player = AirRaidGameTests.player(test);
        try {
            tank.addTag("dr_def_owned");
            tank.setEnergy(0);
            test.assertTrue(tank.boardSeat(player, 0), "Could not board mission tank");
            player.stopRiding();
            test.assertTrue(BattleOrders.crew(tank, false), "Could not re-crew mission tank");
            tank.prepareMissionLoad();
            test.assertTrue(tank.getPersistentData().getBoolean("dr_tank_captured")
                    && tank.getEnergy() == 0 && tank.getAmmoCount("MachineGun") == 0
                    && tank.getAmmoCount(TankGunnerGoal.WEAPON) == 0, "Restocked an early capture");
            test.succeed();
        } finally {
            AirRaidGameTests.remove(player);
            TankCrewGameTests.remove(tank);
        }
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_retry", timeoutTicks = 235)
    public static void retry(GameTestHelper test) {
        var field = field(test);
        var p = field.player;
        var origin = field.origin;
        p.setPos(Vec3.atBottomCenterOf(origin.south(60)));
        var npc = test.spawn(ModEntities.TERRORIST_ANTI_TANK.get(), 11, 8, 11);
        npc.addTag("dr_def_unit");
        // A missed enlistment order must not leave a late reinforcement in its spawn cell forever.
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (x != 0 || z != 0)
            field.fill(x, 0, z, x, 2, z, Blocks.STONE);
        test.runAfterDelay(94, () -> {
            test.assertTrue(npc.distanceTo(p) > 59 && npc.getTarget() == null, "Escaped through solid blocks");
            field.fill(0, 0, 1, 0, 2, 1, Blocks.AIR);
        });
        test.runAfterDelay(215, () -> {
            System.out.println("RAID RETRY initial=60 remaining=" + npc.distanceTo(p));
            boolean retried = npc.distanceTo(p) < 51 && (npc.getTarget() == null
                    || npc.getTarget() == p && npc.weapons.rifle());
            npc.discard();
            field.close();
            test.assertTrue(retried, "No retry, or invalid launcher lock");
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_players", timeoutTicks = 50)
    public static void players(GameTestHelper test) {
        var field = field(test);
        var p = field.player;
        var origin = field.origin;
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
            field.close();
            test.assertTrue(npc.position().equals(BattleOrders.destination(npc)), "Stale disconnected player");
            npc.discard();
            AirRaidGameTests.remove(next);
            System.out.println("RAID PLAYERS creative/spectator/death/reacquisition/removal ok");
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_air", timeoutTicks = 260)
    public static void airPriority(GameTestHelper test) {
        var field = field(test);
        var p = field.player;
        var origin = field.origin;
        // Even a lateral scatter can uncover the player around the first wall. Keep the player
        // hidden from all such positions so resuming combat really does require movement.
        field.fill(-21, 0, 30, 21, 4, 30, Blocks.STONE);
        var ac = AirSupport.call(p, 24);
        test.assertTrue(ac != null, "No aircraft");
        ac.modifyGunData("Bofors", gun -> gun.ammo.set(0));
        ac.getInventory().setStackInSlot(0, net.minecraft.world.item.ItemStack.EMPTY);
        var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 8, 11);
        npc.addTag("dr_def_unit");
        BattleOrders.issue(npc, "attack", p, null, 0);
        var state = new Object() { float scattered, nextGoal = Float.POSITIVE_INFINITY; };
        test.runAfterDelay(95, () -> {
            test.assertTrue(npc.disperse.active() && npc.distanceTo(p) > 39, "Raid overrode dispersal");
            state.scattered = npc.distanceTo(p);
            AirSupport.dismiss(ac);
        });
        // The first pursuit leg should advance, even if dispersal took the soldier
        // farther from the player. A stale stuck timer would send him sideways.
        // Keep the best post-dispersal waypoint instead of sampling one path
        // immediately after the aircraft leaves. Navigation may still be
        // finishing the temporary scatter path on that tick.
        test.onEachTick(() -> {
            if (npc.tickCount < 115 || npc.disperse.active()) return;
            var path = npc.getNavigation().getPath();
            if (path != null && !path.isDone())
                state.nextGoal = Math.min(state.nextGoal,
                        (float) Vec3.atBottomCenterOf(path.getTarget()).distanceTo(p.position()));
        });
        test.runAfterDelay(235, () -> {
            System.out.println("RAID AIR origin=" + origin + " pos=" + npc.position() + " distance=" + npc.distanceTo(p)
                    + " scatter=" + state.scattered + " nextGoal=" + state.nextGoal
                    + " alive=" + npc.isAlive() + " target=" + npc.getTarget() + " active=" + npc.disperse.active());
            boolean resumed = npc.isAlive() && !npc.disperse.active() && npc.distanceTo(p) < 49
                    && state.nextGoal < state.scattered - 4;
            npc.discard();
            field.close();
            test.assertTrue(resumed, "Raid failed to resume after dispersal");
            test.succeed();
        });
    }
}
