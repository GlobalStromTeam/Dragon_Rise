package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.projectile.ProjectileEntity;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** One live engagement per batch. All heights are relative to the attacker's feet. */
@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class CombatTerrainGameTests {
    private enum Field { YARD, RIDGE, STREET }
    private static final BlockPos START = new BlockPos(11, 32, 11);

    private static boolean hitBy(ServerPlayer player, Entity shooter) {
        var damage = player.getLastDamageSource();
        return damage != null && damage.getDirectEntity() instanceof ProjectileEntity round
                && round.getOwner() != null && round.getOwner().getRootVehicle() == shooter;
    }

    private static final class Arena extends AirRaidGameTests.TestField {
        Arena(GameTestHelper test) {
            super(test, START);
        }

        private void building(int x, int z) {
            for (int y = 0; y < 15; y += 5) {
                fill(x, y, z, x + 6, y + 4, z + 8, Blocks.STONE_BRICKS);
                fill(x + 1, y, z + 1, x + 5, y + 3, z + 7, Blocks.AIR);
                int street = x < -3 ? x + 6 : x;
                fill(street, y + 1, z + 3, street, y + 2, z + 5, Blocks.AIR);
            }
            fill(x + 2, 0, z, x + 3, 2, z, Blocks.AIR);
        }

        void build(Field field) {
            fill(-11, -1, -8, 11, -1, 43, Blocks.STONE);
            switch (field) {
                case YARD -> {
                    for (int side : new int[]{-11, 11}) fill(side, 0, -8, side, 3, 43, Blocks.STONE_BRICKS);
                    for (int end : new int[]{-8, 43}) fill(-11, 0, end, 11, 3, end, Blocks.STONE_BRICKS);
                    fill(-3, 0, 10, 3, 3, 10, Blocks.OBSIDIAN);
                    player.setPos(Vec3.atBottomCenterOf(origin.south(23)));
                }
                case RIDGE -> {
                    // Seven terraces rise between rock faces. A spur masks the summit.
                    for (int y = 0; y < 7; y++) fill(-11, y, 10 + 4 * y, 11, y, 43, Blocks.STONE);
                    for (int x : new int[]{-11, 9}) fill(x, 0, 6, x + 2, 10, 33, Blocks.ANDESITE);
                    fill(-2, 2, 14, 2, 7, 15, Blocks.ANDESITE);
                    player.setPos(Vec3.atBottomCenterOf(origin.offset(0, 7, 36)));
                }
                case STREET -> {
                    for (int z : new int[]{-3, 8, 19}) {
                        building(-11, z);
                        building(5, z);
                    }
                    building(-3, 30);
                    // The second floor is reached through the right-hand door. Its street
                    // window stays shut until explicitly opened in the tank trial.
                    for (int i = 0; i < 5; i++) for (int x = 2; x <= 3; x++)
                        set(origin.offset(x, i, 25 + i),
                                Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
                    fill(2, 5, 30, 2, 7, 30, Blocks.AIR);
                    player.setPos(Vec3.atBottomCenterOf(origin.offset(-1, 5, 32)));
                }
            }
        }
    }

    @GameTest(template = "dr_sbw_floor", batch = "foot_yard", timeoutTicks = 640)
    public static void yardFlank(GameTestHelper test) { infantry(test, Field.YARD); }

    @GameTest(template = "dr_sbw_floor", batch = "foot_ridge", timeoutTicks = 640)
    public static void climbRidge(GameTestHelper test) { infantry(test, Field.RIDGE); }

    @GameTest(template = "dr_sbw_floor", batch = "foot_street", timeoutTicks = 640)
    public static void enterUpperFloor(GameTestHelper test) { infantry(test, Field.STREET); }

    private static void infantry(GameTestHelper test, Field field) {
        var arena = new Arena(test);
        arena.build(field);
        var player = arena.player;
        var npc = test.spawn(ModEntities.TERRORIST.get(), START);
        npc.addTag("dr_def_unit");
        var gun = InfantryFireGameTests.rifle(npc).gunData();
        int interval = (int)Math.ceil(1200.0 / (gun.get(GunProp.RPM) * gun.get(GunProp.RPM_MULTIPLIER)));
        var log = new Object() {
            int time, seen, arrived, hit, shots, lastShot, rounds = gun.ammo.get();
            float health = player.getHealth();
            boolean early;
        };
        test.onEachTick(() -> {
            int t = ++log.time;
            if (log.seen == 0 && npc.getTarget() == player) log.seen = t;
            // A rifleman may stop one terrace below the summit. In the street
            // he must reach the player's actual floor, not just see the window.
            boolean close = npc.distanceTo(player) <= 16
                    && Math.abs(npc.getY() - player.getY()) <= (field == Field.RIDGE ? 1.15 : .1);
            if (close && log.arrived == 0) log.arrived = t;
            if (gun.ammo.get() < log.rounds) {
                if (t <= 15 || log.seen == 0) log.early = true;
                if (close) {
                    // Three rounds at the configured AK cadence, not three unrelated peeks.
                    log.shots = t - log.lastShot == interval ? log.shots + 1 : 1;
                    log.lastShot = t;
                }
            }
            log.rounds = gun.ammo.get();
            if (log.hit == 0 && close && log.shots > 0 && player.getHealth() < log.health && hitBy(player, npc))
                log.hit = t;
            log.health = player.getHealth();
            boolean ok = !log.early && log.seen > 15 && log.arrived > 0 && log.shots >= 3 && log.hit > 0;
            if (!ok && t < 610) return;
            String result = "FOOT " + field + " seen=" + log.seen + " arrived=" + log.arrived
                    + " closeShots=" + log.shots + " lastShot=" + log.lastShot + " hit=" + log.hit + " hp=" + player.getHealth()
                    + " early=" + log.early + " pos=" + npc.position() + " player=" + player.position();
            System.out.println(result);
            npc.discard();
            arena.close();
            test.assertTrue(ok, result);
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_yard", timeoutTicks = 340)
    public static void courtyardContact(GameTestHelper test) { tank(test, Field.YARD); }

    @GameTest(template = "dr_sbw_floor", batch = "tank_ridge", timeoutTicks = 340)
    public static void summitContact(GameTestHelper test) { tank(test, Field.RIDGE); }

    @GameTest(template = "dr_sbw_floor", batch = "tank_street", timeoutTicks = 340)
    public static void upperWindow(GameTestHelper test) { tank(test, Field.STREET); }

    private static void tank(GameTestHelper test, Field field) {
        var arena = new Arena(test);
        arena.build(field);
        var player = arena.player;
        var tank = test.spawn(ModEntities.T55A.get(), START);
        tank.setBodyRotationFromEuler(0, 0, 0);
        tank.addTag("dr_def_owned");
        test.assertTrue(BattleOrders.crew(tank, false), "No defense crew");
        var driver = (TerroristEntity)tank.getNthEntity(0);
        var gunner = (TerroristEntity)tank.getNthEntity(1);
        driver.addTag("dr_def_unit");
        gunner.addTag("dr_def_unit");
        var log = new Object() { int time, seen, coax, station, shot, hit; boolean hidden; };
        test.onEachTick(() -> {
            int t = ++log.time;
            if (t == 8) {
                log.coax = tank.getAmmoCount("MachineGun");
                log.station = tank.getAmmoCount(TankGunnerGoal.WEAPON);
            }
            int coax = log.coax - tank.getAmmoCount("MachineGun");
            int station = log.station - tank.getAmmoCount(TankGunnerGoal.WEAPON);
            if (log.seen == 0 && (driver.getTarget() == player || gunner.getTarget() == player)) log.seen = t;
            if (log.shot == 0 && (coax > 0 || station > 0)) log.shot = t;
            if (t == 25) {
                log.hidden = log.seen == 0 && log.shot == 0 && player.getHealth() == player.getMaxHealth()
                        && log.coax > 0 && log.station > 0 && tank.getEnergy() > 0;
                if (field == Field.STREET) arena.fill(-2, 5, 30, 0, 7, 30, Blocks.AIR);
                else if (field == Field.RIDGE) player.setPos(player.position().add(8, 0, 0));
            }
            if (log.hit == 0 && player.getHealth() < player.getMaxHealth() && hitBy(player, tank)) log.hit = t;
            boolean ok = log.hidden && log.seen > 25 && log.shot >= log.seen && log.hit >= log.shot;
            if (!ok && t < 310) return;
            String result = "TANK " + field + " hidden=" + log.hidden + " seen=" + log.seen + " shot=" + log.shot
                    + " hit=" + log.hit + " spent=" + coax + "/" + station + " hp=" + player.getHealth()
                    + " pos=" + tank.position() + " player=" + player.position();
            System.out.println(result);
            TankCrewGameTests.remove(tank);
            arena.close();
            test.assertTrue(ok, result);
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_change_floors", timeoutTicks = 340)
    public static void changeFloors(GameTestHelper test) {
        var arena = new Arena(test);
        arena.build(Field.STREET);
        arena.fill(-2, 5, 30, 0, 7, 30, Blocks.AIR);
        var player = arena.player;
        var tank = test.spawn(ModEntities.T55A.get(), START);
        tank.setBodyRotationFromEuler(0, 0, 0);
        tank.addTag("dr_danger_raid");
        test.assertTrue(BattleOrders.crew(tank, false), "Missing crew");
        var driver = (TerroristEntity)tank.getNthEntity(0);
        var gunner = (TerroristEntity)tank.getNthEntity(1);
        BattleOrders.issue(driver, "hold", null, null, 0);
        var log = new Object() {
            int time, lowerHit, open, seen, hit, coax, station;
            boolean tracked, injured;
            float hp = player.getHealth();
        };
        test.onEachTick(() -> {
            int t = ++log.time;
            boolean hit = player.getHealth() < log.hp && hitBy(player, tank);
            boolean seen = driver.getTarget() == player || gunner.getTarget() == player;
            if (log.lowerHit == 0 && hit) {
                log.lowerHit = t;
                // Shut the old window, then move the player out of sight to a
                // different window upstairs. Suppression of the old window is legal.
                arena.fill(-2, 5, 30, 0, 7, 30, Blocks.OBSIDIAN);
                player.setPos(Vec3.atBottomCenterOf(arena.origin.offset(1, 10, 31)));
            } else if (log.lowerHit != 0 && log.open == 0) {
                log.injured |= player.getHealth() < log.hp;
                if (t >= log.lowerHit + 3) log.tracked |= seen || tank.aiTurretTarget("main") != null
                        || tank.aiTurretTarget("station") != null;
                if (t == log.lowerHit + 16) {
                    log.open = t;
                    log.coax = tank.getAmmoCount("MachineGun");
                    log.station = tank.getAmmoCount(TankGunnerGoal.WEAPON);
                    arena.fill(0, 10, 30, 2, 12, 30, Blocks.AIR);
                }
            } else if (log.open != 0) {
                if (seen && log.seen == 0) log.seen = t;
                if (hit) log.hit = t;
            }
            log.hp = player.getHealth();
            if (log.hit == 0 && t < 310) return;
            boolean spent = tank.getAmmoCount("MachineGun") < log.coax
                    || tank.getAmmoCount(TankGunnerGoal.WEAPON) < log.station;
            String result = "TANK FLOORS lowerHit=" + log.lowerHit + " tracked=" + log.tracked
                    + " injured=" + log.injured + " open=" + log.open + " seen=" + log.seen
                    + " upperHit=" + log.hit + " spent=" + spent;
            System.out.println(result);
            TankCrewGameTests.remove(tank);
            arena.close();
            test.assertTrue(log.lowerHit > 0 && !log.tracked && !log.injured && log.open > log.lowerHit
                    && log.seen > log.open && log.hit >= log.seen && spent, result);
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_track")
    public static void freshTrack(GameTestHelper test) {
        var track = new PatrolFireControl.PlayerTrack();
        var player = test.makeMockPlayer();
        var other = test.makeMockPlayer();
        Vec3 origin = Vec3.atBottomCenterOf(test.absolutePos(START));
        player.setPos(origin);
        test.assertTrue(track.velocity(player, 1).equals(Vec3.ZERO), "Led an unseen player");
        player.setPos(origin.add(.25, .25, 0));
        test.assertTrue(track.velocity(player, 2).equals(new Vec3(.25, 0, 0)), "Missed a horizontal step");
        player.setPos(origin.add(.5, 0, 0));
        test.assertTrue(track.velocity(player, 4).equals(Vec3.ZERO), "Extrapolated across a gap in sight");
        player.setPos(origin.add(6, 0, 0));
        test.assertTrue(track.velocity(player, 5).equals(Vec3.ZERO), "Led a teleport");
        other.setPos(origin.add(6.25, 0, 0));
        test.assertTrue(track.velocity(other, 6).equals(Vec3.ZERO), "Transferred the old player's velocity");
        other.setPos(origin.add(6, 0, 0));
        test.assertTrue(track.velocity(other, 7).equals(new Vec3(-.25, 0, 0)), "Failed to reacquire motion");
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_crossing", timeoutTicks = 420)
    public static void crossingPlayer(GameTestHelper test) {
        firingRange(test, 55, true);
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_distant", timeoutTicks = 420)
    public static void stationaryPlayer(GameTestHelper test) {
        firingRange(test, 86, false);
    }

    private static void firingRange(GameTestHelper test, int distance, boolean crossing) {
        // Centre the flight path on the fixture's simulation area. At its outer edge
        // chunks may have terrain long before their projectile entities can tick.
        var arena = new Arena(test);
        int near = -distance / 2, far = near + distance, travel = crossing ? 15 : 0;
        arena.fill(-5, -1, near - 6, 5, -1, near + 6, Blocks.STONE);
        arena.fill(-travel - 2, -1, far - 2, travel + 2, -1, far + 2, Blocks.STONE);
        var origin = test.absolutePos(START);
        var start = Vec3.atBottomCenterOf(origin.offset(-travel, 0, far));
        AirRaidGameTests.onLoadedRange(test, origin.offset(-travel, 0, near), origin.offset(travel, 0, far),
                arena::close, () -> trackPlayer(arena, START.south(near), start, distance, crossing));
    }

    private static Runnable trackPlayer(Arena arena, BlockPos spawn, Vec3 start, int distance, boolean crossing) {
        var test = arena.test;
        var player = arena.player;
        player.setPos(start);
        var tank = test.spawn(ModEntities.T55A.get(), spawn);
        tank.setBodyRotationFromEuler(0, 0, 0);
        tank.addTag("dr_danger_raid");
        test.assertTrue(BattleOrders.crew(tank, false), "Missing crew");
        var driver = (TerroristEntity) tank.getNthEntity(0);
        var gunner = (TerroristEntity) tank.getNthEntity(1);
        BattleOrders.issue(driver, "hold", null, null, 0);
        var log = new Object() { int time, seen, first, hits, coax, station, driverHits, gunnerHits; };
        return () -> {
            int t = ++log.time;
            log.coax = Math.max(log.coax, tank.getAmmoCount("MachineGun"));
            log.station = Math.max(log.station, tank.getAmmoCount(TankGunnerGoal.WEAPON));
            if (log.seen == 0 && (driver.getTarget() == player || gunner.getTarget() == player)) log.seen = t;
            if (player.getHealth() < player.getMaxHealth() && hitBy(player, tank)) {
                if (log.first == 0) log.first = t;
                log.hits++;
                var round = (ProjectileEntity) player.getLastDamageSource().getDirectEntity();
                if (round.getOwner() == driver) log.driverHits++;
                if (round.getOwner() == gunner) log.gunnerHits++;
            }
            player.setHealth(player.getMaxHealth());
            // A server player's position can change without horizontal deltaMovement.
            player.setDeltaMovement(Vec3.ZERO);
            player.setPos(crossing ? start.add(.25 * t, 0, 0) : start);
            if (t < 120) return;
            int coax = log.coax - tank.getAmmoCount("MachineGun");
            int station = log.station - tank.getAmmoCount(TankGunnerGoal.WEAPON);
            String result = "TANK " + (crossing ? "CROSSING" : "DISTANT") + " seen=" + log.seen
                    + " first=" + log.first + " hitTicks=" + log.hits + " byCrew=" + log.driverHits + "/" + log.gunnerHits
                    + " spent=" + coax + "/" + station + " distance=" + tank.distanceTo(player);
            System.out.println(result);
            boolean ok = log.seen > 0 && log.first >= log.seen && log.hits >= 3 && coax > 0 && station > 0
                    && tank.distanceTo(player) > distance - 1
                    && log.driverHits >= 3 && log.gunnerHits >= 3;
            TankCrewGameTests.remove(tank);
            arena.close();
            test.assertTrue(ok, result);
            test.succeed();
        };
    }
}
