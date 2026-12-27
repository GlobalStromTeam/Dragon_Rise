package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.api.event.ProjectileHitEvent;
import com.atsuishio.superbwarfare.entity.projectile.SmallCannonShellEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.AirRaidGameTests.TestField;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class Zu23GameTests {
    private static final BlockPos START = new BlockPos(11, 26, 11);
    private static final Map<UUID, Log> ACTIVE = new HashMap<>();

    private static final class Log {
        int shots, airShots, civilianShots;
        final Map<UUID, Integer> hits = new HashMap<>();
        int hits(Entity e) { return hits.getOrDefault(e.getUUID(), 0); }
    }

    // A shell can be spawned and hit within the same server tick.
    @SubscribeEvent public static void fired(EntityJoinLevelEvent event) {
        if (ACTIVE.isEmpty() || !(event.getEntity() instanceof SmallCannonShellEntity shot)
                || shot.getOwner() == null || !(shot.getOwner().getRootVehicle() instanceof ZU23Entity gun)) return;
        var log = ACTIVE.get(gun.getUUID());
        if (log == null) return;
        log.shots++;
        var target = gun.npcTarget();
        if (target instanceof CivilianEntity) log.civilianShots++;
        if (target != null && target.getRootVehicle() instanceof VehicleEntity v && v.isAerialVehicle()) log.airShots++;
    }

    @SubscribeEvent public static void hit(ProjectileHitEvent.HitEntity event) {
        if (ACTIVE.isEmpty() || !(event.getProjectile() instanceof SmallCannonShellEntity)
                || event.getOwner() == null) return;
        var log = ACTIVE.get(event.getOwner().getRootVehicle().getUUID());
        if (log == null) return;
        var target = event.getTarget();
        if (target instanceof PartEntity<?> part) target = part.getParent();
        log.hits.merge(target.getRootVehicle().getUUID(), 1, Integer::sum);
    }

    private static final class Range extends TestField {
        final Log log = new Log();
        ZU23Entity gun;
        TerroristEntity gunner;

        Range(GameTestHelper test) {
            super(test, START);
            fill(-10, -1, -4, 10, -1, 36, Blocks.STONE);
            player.setPos(Vec3.atBottomCenterOf(origin.south(26)));
        }

        void deploy() {
            gun = test.spawn(ModEntities.ZU23.get(), START);
            gun.setBodyRotationFromEuler(0, 0, 0);
            gun.modifyGunData("Cannon", data -> data.ammo.set(120));
            gunner = test.spawn(ModEntities.TERRORIST_ANTI_AIR.get(), START);
            gunner.setPersistenceRequired();
            test.assertTrue(gun.boardSeat(gunner, 0) && gun.getNthEntity(0) == gunner, "No ZU-23 operator");
            ACTIVE.put(gun.getUUID(), log);
        }

        void finish(boolean ok, String report) {
            String result = "ZU23 " + report + " fired=" + log.shots + " air=" + log.airShots
                    + " ammo=" + gun.getAmmoCount("Cannon") + " target=" + gun.npcTarget()
                    + " turret=" + gun.getTurretYaw(0) + "/" + gun.getTurretPitch(0)
                    + " playerHits=" + log.hits(player);
            System.out.println(result);
            close();
            test.assertTrue(ok, result);
            test.succeed();
        }

        @Override void close() {
            if (gun != null) ACTIVE.remove(gun.getUUID());
            if (gunner != null) gunner.discard();
            if (gun != null) gun.discard();
            super.close();
        }
    }

    private static void arena(GameTestHelper test, Function<Range, Runnable> encounter) {
        var r = new Range(test);
        AirRaidGameTests.onLoadedRange(test, r.origin.offset(-18, 0, -8), r.origin.offset(18, 0, 45),
                r::close, () -> {
                    r.deploy();
                    return encounter.apply(r);
                });
    }

    @GameTest(template = "dr_sbw_floor", batch = "zu23_ground", timeoutTicks = 540)
    public static void groundPriority(GameTestHelper test) {
        arena(test, r -> {
            var civilian = test.spawn(ModEntities.CIVILIAN_FEMALE.get(), START.east(6).south(17));
            civilian.setNoAi(true);
            return new Runnable() {
                int t, playerHit;
                boolean selected, wrong, fallback;
                @Override public void run() {
                    ++t;
                    var target = r.gun.npcTarget();
                    if (playerHit == 0) {
                        selected |= target == r.player;
                        wrong |= target == civilian || r.log.civilianShots != 0;
                        if (r.log.hits(r.player) > 0 && r.player.getHealth() < r.player.getMaxHealth()) {
                            playerHit = t;
                            r.player.setGameMode(GameType.SPECTATOR);
                        }
                    } else fallback |= target == civilian || r.log.civilianShots > 0;
                    boolean ok = selected && !wrong && playerHit > 0 && fallback && r.log.hits(civilian) > 0
                            && civilian.getHealth() < civilian.getMaxHealth()
                            && r.log.shots >= 2 && r.gun.getAmmoCount("Cannon") < 120;
                    if (!ok && t < 230) return;
                    civilian.discard();
                    r.finish(ok, "ground playerFirst=" + selected + " wrong=" + wrong + " firstHit=" + playerHit
                            + " fallback=" + fallback + " civilianHits=" + r.log.hits(civilian));
                }
            };
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "zu23_air", timeoutTicks = 625)
    public static void airPriority(GameTestHelper test) {
        arena(test, r -> new Runnable() {
            int t, arrived, departed, hits, airHits;
            float initialHealth;
            VehicleEntity helicopter;
            ServerPlayer pilot;
            boolean selected;
            @Override public void run() {
                ++t;
                if (arrived == 0 && r.log.hits(r.player) > 0) {
                    arrived = t;
                    helicopter = test.spawn(ModEntities.MI8.get(), START.offset(-9, 19, 36));
                    helicopter.setEnergy(helicopter.getMaxEnergy());
                    initialHealth = helicopter.getHealth();
                    pilot = AirRaidGameTests.player(test);
                    pilot.setGameMode(GameType.SURVIVAL);
                    pilot.setPos(helicopter.position());
                    test.assertTrue(helicopter.boardSeat(pilot, 0), "No Mi-8 pilot");
                }
                if (helicopter != null) {
                    // Keep the occupied vehicle in the same airborne test position.
                    Vec3 hover = Vec3.atBottomCenterOf(r.origin.offset(-9, 19, 36));
                    helicopter.moveTo(hover.x, hover.y, hover.z);
                    helicopter.setDeltaMovement(Vec3.ZERO);
                    helicopter.setOnGround(false);
                    selected |= r.gun.npcTarget() == pilot;
                    airHits = r.log.hits(helicopter);
                    if ((selected && r.log.airShots > 0 && (airHits > 0 || helicopter.getHealth() < initialHealth)) || t >= 300) {
                        AirRaidGameTests.remove(pilot);
                        helicopter.discard();
                        helicopter = null;
                        hits = r.log.hits(r.player);
                        departed = t;
                    }
                }
                boolean ok = selected && departed > 0 && departed < 300 && r.log.airShots > 0 && r.gun.npcTarget() == r.player
                        && r.log.hits(r.player) > hits && r.gun.getAmmoCount("Cannon") < 120;
                if (ok || t >= 320) r.finish(ok, "air entered=" + arrived + " selected=" + selected
                        + " airHits=" + airHits + " left=" + departed + " resumed=" + ok);
            }
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "zu23_exclusions", timeoutTicks = 590)
    public static void excludedTargetsAndPlayerControl(GameTestHelper test) {
        arena(test, r -> {
            var ally = test.spawn(ModEntities.TERRORIST.get(), START.west(6).south(18));
            ally.setNoAi(true);
            var board = test.getLevel().getScoreboard();
            var team = board.addPlayerTeam("zu23_allies");
            board.addPlayerToTeam(r.gunner.getScoreboardName(), team);
            r.player.setGameMode(GameType.CREATIVE);
            return new Runnable() {
                int t, violation, takeover, ammo, shots;
                ServerPlayer driver;
                @Override public void run() {
                    ++t;
                    if (t <= 125 && violation == 0 && (r.gun.npcTarget() != null || r.log.shots != 0
                            || r.gun.getAmmoCount("Cannon") != 120)) violation = t;
                    if (t == 25) r.player.setGameMode(GameType.SPECTATOR);
                    if (t == 50) {
                        board.addPlayerToTeam(r.player.getScoreboardName(), team);
                        r.player.setGameMode(GameType.SURVIVAL);
                    }
                    if (t == 75) {
                        board.removePlayerTeam(team);
                        r.fill(-4, 0, 12, 4, 5, 12, Blocks.STONE);
                    }
                    if (t == 100) {
                        r.gunner.addTag("dr_passive");
                        r.fill(-4, 0, 12, 4, 5, 12, Blocks.AIR);
                    }
                    if (t == 125) r.gunner.removeTag("dr_passive");
                    if (t > 125 && takeover == 0 && r.log.hits(r.player) > 0) {
                        takeover = t;
                        shots = r.log.shots;
                        ammo = r.gun.getAmmoCount("Cannon");
                        r.gunner.stopRiding();
                        r.gunner.discard();
                        driver = AirRaidGameTests.player(test);
                        driver.setPos(r.gun.position());
                        test.assertTrue(r.gun.boardSeat(driver, 0), "Player could not take over");
                    }
                    if ((takeover > 0 && t >= takeover + 45) || t >= 280) {
                        boolean ok = violation == 0 && takeover > 125 && r.gun.getNthEntity(0) == driver
                                && r.gun.npcTarget() == null && r.log.shots == shots && r.gun.getAmmoCount("Cannon") == ammo;
                        if (driver != null) AirRaidGameTests.remove(driver);
                        ally.discard();
                        r.finish(ok, "protected violationTick=" + violation + " takeover=" + takeover + " idle=" + ok);
                    }
                }
            };
        });
    }
}
