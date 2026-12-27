package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.AirRaidGameTests.TestField;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.function.Function;

@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class TankHelicopterGameTests {
    private static final BlockPos START = new BlockPos(11, 28, 11);
    private static Trial active;

    private static void arena(GameTestHelper test, Function<TestField, Runnable> trial) {
        var field = new TestField(test, START);
        field.fill(-10, -1, -9, 10, -1, 52, Blocks.STONE);
        field.player.setGameMode(GameType.CREATIVE);
        field.player.setPos(Vec3.atBottomCenterOf(field.origin.west(6)));
        AirRaidGameTests.onLoadedRange(test, field.origin.offset(-10, 0, -9), field.origin.offset(10, 0, 54),
                field::close, () -> trial.apply(field));
    }

    private static PatrolTankEntity patrol(TestField field) {
        var tank = TankCrewGameTests.patrol(field.test, "t55a", START);
        tank.addTag("dr_hold");
        return tank;
    }

    // Hold a real registered MI-8 at a fixed test point; its crew, tank AI and projectiles tick normally.
    private static void hover(VehicleEntity helicopter, Vec3 point) {
        helicopter.setPos(point);
        helicopter.setDeltaMovement(Vec3.ZERO);
        helicopter.setOnGround(false);
    }

    private static VehicleEntity helicopter(TestField field) {
        var heli = field.test.spawn(ModEntities.MI8.get(), START.south(42).above(8));
        heli.setNoGravity(true);
        return heli;
    }

    @SubscribeEvent
    public static void shot(EntityJoinLevelEvent event) {
        if (active == null || !(event.getEntity() instanceof Projectile shot) || shot.getOwner() != active.shooter
                || !active.heli.getStringUUID().equals(active.tank.aiTurretTarget(active.turret))) return;
        active.shots++;
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_heli_station", timeoutTicks = 620)
    public static void helicopterStation(GameTestHelper test) { arena(test, field -> new Trial(field, true)); }

    @GameTest(template = "dr_sbw_floor", batch = "tank_heli_main", timeoutTicks = 620)
    public static void helicopterMain(GameTestHelper test) { arena(test, field -> new Trial(field, false)); }

    private static final class Trial implements Runnable {
        final TestField field;
        final PatrolTankEntity tank;
        final TerroristEntity driver, shooter;
        final PeacekeeperEntity ground;
        final VehicleEntity heli;
        final String turret, weapon;
        final Vec3 near, far, groundPoint;
        int ticks, shots, rounds, initialFire, airFire, resumedFire;
        boolean initialLock, airLock, groundHeld, resumed, distantLock;

        Trial(TestField field, boolean station) {
            this.field = field;
            var test = field.test;
            tank = patrol(field);
            driver = (TerroristEntity)tank.getNthEntity(0);
            if (!station) {
                tank.removeTag("dr_patrol");
                tank.getNthEntity(1).discard();
            }
            shooter = station ? (TerroristEntity)tank.getNthEntity(1) : driver;
            turret = station ? "station" : "main";
            weapon = station ? TankGunnerGoal.WEAPON : "MachineGun";
            rounds = tank.getAmmoCount(weapon);
            ground = test.spawn(ModEntities.PEACEKEEPERS.get(PeacekeeperEntity.Uniform.CHINA).get(), START.south(17).west(3));
            ground.setNoAi(true);
            ground.setNoGravity(true);
            ground.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            ground.setHealth(1000);
            ground.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            groundPoint = ground.position().add(0, .7, 0);
            ground.setPos(groundPoint);
            near = Vec3.atBottomCenterOf(field.origin.south(42).above(station ? 9 : 6));
            far = near.add(0, 128, 0);
            heli = helicopter(field);
            hover(heli, far);
            test.assertTrue(heli.boardSeat(field.player, 0), "Cannot pilot MI-8");
            field.player.setGameMode(GameType.SURVIVAL);
            active = this;
        }

        @Override public void run() {
            ticks++;
            // Keep the same live ground contact for all three phases, despite two real guns firing at it.
            if (ground.isAlive()) {
                ground.setPos(groundPoint);
                ground.setDeltaMovement(Vec3.ZERO);
                ground.setHealth(ground.getMaxHealth());
            }
            boolean close = ticks > 75 && ticks <= 185;
            int current = tank.getAmmoCount(weapon);
            int spent = Math.max(0, rounds - current);
            rounds = current;
            String lock = tank.aiTurretTarget(turret);
            if (ticks > 20 && ticks <= 75) {
                initialLock |= ground.getStringUUID().equals(lock);
                distantLock |= heli.getStringUUID().equals(lock);
                if (ground.getStringUUID().equals(lock)) initialFire += spent;
            } else if (close && heli.getStringUUID().equals(lock)) {
                airLock = true;
                airFire += spent;
                groundHeld |= driver == shooter || driver.getTarget() == ground;
            } else if (ticks > 205) {
                distantLock |= heli.getStringUUID().equals(lock);
                resumed |= ground.getStringUUID().equals(lock);
                if (ground.getStringUUID().equals(lock)) resumedFire += spent;
            }
            hover(heli, ticks >= 75 && ticks < 185 ? near : far);
            if (ticks < 270 && !(ticks > 205 && resumedFire > 0)) return;
            boolean pass = initialLock && initialFire > 0 && airLock && airFire > 0 && shots > 0 && groundHeld
                    && resumed && resumedFire > 0 && !distantLock && heli.getActiveDriver() == field.player;
            String report = "TANK HELI " + turret + " initial=" + initialLock + "/" + initialFire
                    + " air=" + airLock + "/" + airFire + " spawned=" + shots + " groundHeld=" + groundHeld
                    + " resumed=" + resumed + "/" + resumedFire + " distantLock=" + distantLock
                    + " pilot=" + (heli.getActiveDriver() == field.player) + " hp=" + heli.getHealth()
                    + " groundAlive=" + ground.isAlive() + " groundHp=" + ground.getHealth()
                    + " groundDelta=" + ground.position().subtract(tank.position())
                    + " driverTarget=" + driver.getTarget() + " stationTarget=" + tank.aiTurretTarget("station")
                    + " stationView=" + CombatSenses.stationView(tank, CombatSenses.aimPoint(ground))
                    + " clear=" + CombatSenses.clear(tank, tank.getShootPos(weapon, 1f), CombatSenses.aimPoint(ground));
            System.out.println(report);
            active = null;
            field.player.stopRiding();
            heli.discard();
            ground.discard();
            TankCrewGameTests.remove(tank);
            field.close();
            field.test.assertTrue(pass, report);
            field.test.succeed();
        }
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_heli_exclusions", timeoutTicks = 490)
    public static void helicopterExclusions(GameTestHelper test) {
        arena(test, field -> {
            var tank = patrol(field);
            var heli = helicopter(field);
            var near = Vec3.atBottomCenterOf(field.origin.south(42).above(8));
            var ally = test.spawn(ModEntities.TERRORIST_PILOT.get(), START.south(42).above(8));
            ally.setNoAi(true);
            var board = test.getLevel().getScoreboard();
            var team = board.addPlayerTeam("tank_heli_ally");
            board.addPlayerToTeam(tank.getScoreboardName(), team);
            board.addPlayerToTeam(field.player.getScoreboardName(), team);
            return new Runnable() {
                int ticks, main, station;
                boolean locked;
                @Override public void run() {
                    hover(heli, near);
                    if (++ticks == 10) {
                        main = tank.getAmmoCount("MachineGun");
                        station = tank.getAmmoCount(TankGunnerGoal.WEAPON);
                    }
                    locked |= tank.aiTurretTarget("station") != null || tank.aiTurretTarget("main") != null;
                    if (ticks == 30) test.assertTrue(heli.boardSeat(ally, 0), "Friendly pilot failed");
                    if (ticks == 65) {
                        ally.discard();
                        test.assertTrue(heli.boardSeat(field.player, 0), "Player pilot failed");
                        field.player.setGameMode(GameType.SURVIVAL);
                    }
                    if (ticks == 100) {
                        field.player.setGameMode(GameType.CREATIVE);
                        board.removePlayerTeam(team);
                    }
                    if (ticks < 135) return;
                    boolean pass = !locked && main > 0 && station > 0 && main == tank.getAmmoCount("MachineGun")
                            && station == tank.getAmmoCount(TankGunnerGoal.WEAPON);
                    field.player.stopRiding();
                    heli.discard();
                    TankCrewGameTests.remove(tank);
                    field.close();
                    test.assertTrue(pass, "T-55 acquired empty, friendly, same-team or creative helicopter");
                    test.succeed();
                }
            };
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_heli_player", timeoutTicks = 420)
    public static void helicopterPlayerTank(GameTestHelper test) {
        arena(test, field -> {
            var tank = test.spawn(ModEntities.T55A.get(), START);
            tank.setEnergy(tank.getMaxEnergy());
            tank.modifyGunData("MachineGun", data -> data.ammo.set(48));
            tank.modifyGunData(TankGunnerGoal.WEAPON, data -> data.ammo.set(48));
            field.player.setGameMode(GameType.SURVIVAL);
            test.assertTrue(tank.boardSeat(field.player, 0), "Player driver failed");
            var heli = helicopter(field);
            var pilot = test.spawn(ModEntities.PEACEKEEPERS.get(PeacekeeperEntity.Uniform.ITALY).get(), START.south(42).above(8));
            pilot.setNoAi(true);
            test.assertTrue(heli.boardSeat(pilot, 0), "MI-8 pilot failed");
            var near = Vec3.atBottomCenterOf(field.origin.south(42).above(8));
            return new Runnable() {
                int ticks;
                boolean locked;
                @Override public void run() {
                    hover(heli, near);
                    locked |= tank.aiTurretTarget("main") != null || tank.aiTurretTarget("station") != null;
                    if (++ticks < 75) return;
                    boolean pass = !locked && tank.getActiveDriver() == field.player && tank.getNthEntity(1) == null
                            && tank.getAmmoCount("MachineGun") == 48 && tank.getAmmoCount(TankGunnerGoal.WEAPON) == 48;
                    field.player.stopRiding();
                    pilot.discard();
                    heli.discard();
                    tank.discard();
                    field.close();
                    test.assertTrue(pass, "Player tank acquired or engaged helicopter autonomously");
                    test.succeed();
                }
            };
        });
    }
}
