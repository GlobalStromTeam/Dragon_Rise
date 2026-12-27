package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.atsuishio.superbwarfare.init.ModDamageTypes;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.PeacekeeperEntity.Uniform;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.redabysslucia.dragonrise_reforge.entities.ArmoredCarGoal.*;
import static com.redabysslucia.dragonrise_reforge.entities.TankCrewGameTests.*;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class TankEscortGameTests {
    private static PathfinderMob controlled(PatrolTankEntity tank) {
        var driver = (PathfinderMob)tank.getNthEntity(0);
        driver.setNoAi(true);
        ((PathfinderMob)tank.getNthEntity(1)).setNoAi(true);
        return driver;
    }

    @GameTest(template = "dr_sbw_floor", batch = "escort_column", setupTicks = 10, timeoutTicks = 225)
    public static void followTracks(GameTestHelper test) {
        var range = new TankTrafficGameTests.Range(test, 28);
        var tank = patrol(test, "t55a", new BlockPos(11, 219, 9));
        var driver = controlled(tank);
        var left = test.spawn(ModEntities.TERRORIST.get(), 3, 218, 6);
        var right = test.spawn(ModEntities.TERRORIST_SNIPER.get(), 19, 218, 6);
        var tail = test.spawn(ModEntities.TERRORIST_ANTI_TANK.get(), 11, 218, 1);
        class Trial { int ticks; Vec3 start; double tailZ; }
        var trial = new Trial();
        test.onEachTick(() -> {
            if (++trial.ticks < 36) return;
            if (trial.ticks == 36) {
                trial.start = tank.position();
                trial.tailZ = tail.getZ();
            }
            double travel = tank.getZ() - trial.start.z;
            tank.processInput(TankEscort.guard(tank, driver, travel < 5 ? FORWARD : BRAKE));
            double x1 = left.getX() - tank.getX(), x2 = right.getX() - tank.getX();
            double rear = tank.getZ() - tail.getZ();
            boolean line = x1 < -3 && x1 > -6.5 && x2 > 3 && x2 < 6.5
                    && Math.abs(left.getZ() - tank.getZ()) < 4 && Math.abs(right.getZ() - tank.getZ()) < 4
                    && rear > 5 && rear < 9 && Math.abs(tail.getX() - tank.getX()) < 2.6;
            boolean moved = travel > 4 && tail.getZ() - trial.tailZ > 3;
            if (trial.ticks < 195 && !(line && moved)) return;
            try {
                test.assertTrue(line && moved, "Escort travel=" + travel + " hull=" + tank.position() + " L="
                        + left.position() + " R=" + right.position() + " rear=" + tail.position());
                test.succeed();
            } finally {
                left.discard();
                right.discard();
                tail.discard();
                remove(tank);
                range.close();
            }
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "escort_reverse", timeoutTicks = 205)
    public static void yieldBeforeReverse(GameTestHelper test) {
        var tank = patrol(test, "amx56", 14);
        var driver = controlled(tank);
        class Trial { int ticks; PeacekeeperEntity foot; Vec3 start; boolean braked, clear, premature; }
        var trial = new Trial();
        test.onEachTick(() -> {
            if (++trial.ticks < 35) return;
            if (trial.ticks == 35) {
                trial.start = tank.position();
                trial.foot = test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.CHINA).get(), 11, 2, 8);
                trial.foot.setPos(trial.start.add(0, .1, -6.3));
            }
            var foot = trial.foot;
            double lateral = Math.abs(foot.getX() - tank.getX());
            short keys = TankEscort.guard(tank, driver, REVERSE);
            tank.processInput(keys);
            trial.braked |= keys == BRAKE && lateral < 1;
            trial.premature |= tank.backInputDown() && lateral < 3;
            trial.clear |= tank.backInputDown() && lateral > 3.2;
            boolean moving = trial.start.z - tank.getZ() > .35;
            if (trial.ticks < 175 && !(moving && trial.clear)) return;
            try {
                test.assertTrue(trial.braked && !trial.premature && trial.clear && moving
                        && foot.getHealth() == foot.getMaxHealth(), "Reverse brake=" + trial.braked + " early="
                        + trial.premature + " clear=" + trial.clear + " foot=" + foot.position() + " vehicle="
                        + tank.position() + " HP=" + foot.getHealth());
                test.succeed();
            } finally {
                foot.discard();
                remove(tank);
            }
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "escort_cover", timeoutTicks = 275)
    public static void mobileCover(GameTestHelper test) {
        var tank = patrol(test, "leopard_1", 11);
        controlled(tank);
        var soldier = test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.FRANCE).get(), 6, 2, 5);
        // The hull can still intercept a dispersed round once the centre line opens.
        // Replay the same burst so random friendly-fire vetoes don't measure aim time.
        InfantryFireGameTests.seedSpread(soldier, 1225L);
        var enemy = test.spawn(ModEntities.TERRORIST.get(), 11, 2, 20);
        enemy.setNoAi(true);
        enemy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        enemy.setHealth(1000);
        var escort = soldier.combat().escort;
        var gun = MobGunData.from(soldier).gunData();
        class Trial { int ticks, rounds, exposedTicks, openTicks, firstOpen; boolean covered, exposedShot, unsafeShot; }
        var trial = new Trial();
        trial.rounds = gun.ammo.get();
        test.onEachTick(() -> {
            trial.ticks++;
            boolean shield = escort.screened(CombatSenses.aimPoint(enemy));
            if (!shield) {
                trial.exposedTicks++;
                if (!FireLanes.blocked(soldier, soldier.getEyePosition(), CombatSenses.aimPoint(enemy), 0)) {
                    trial.openTicks++;
                    if (trial.covered && escort.peeking() && trial.firstOpen == 0) trial.firstOpen = trial.ticks;
                }
            }
            trial.covered |= shield && soldier.getZ() < tank.getZ() - 4.5 && Math.abs(soldier.getX() - tank.getX()) < 2;
            boolean shot = gun.ammo.get() < trial.rounds;
            trial.rounds = gun.ammo.get();
            trial.unsafeShot |= shield && shot;
            trial.exposedShot |= trial.covered && !shield && shot;
            if (trial.ticks < 245 && !trial.exposedShot) return;
            try {
                System.out.println("Tank peek: open=" + trial.firstOpen + " shot=" + trial.ticks);
                test.assertTrue(trial.firstOpen > 0 && trial.ticks - trial.firstOpen <= 3
                        && trial.covered && trial.exposedShot && !trial.unsafeShot, "Cover=" + trial.covered
                        + " shot=" + trial.exposedShot + " unsafe=" + trial.unsafeShot + " infantry=" + soldier.position()
                        + " tank=" + tank.position() + " rounds=" + trial.rounds + " target=" + soldier.getTarget()
                        + " exposed=" + trial.exposedTicks + " open=" + trial.openTicks);
                test.succeed();
            } finally {
                soldier.discard();
                enemy.discard();
                remove(tank);
            }
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "escort_impact", timeoutTicks = 300)
    public static void impactDiscipline(GameTestHelper test) {
        // The patrol command needs a ticking chunk even for this one-tick check.
        var from = test.absolutePos(new BlockPos(11, 3, 6));
        AirRaidGameTests.onLoadedRange(test, from, from.south(11), () -> {}, () -> () -> checkImpact(test));
    }

    private static void checkImpact(GameTestHelper test) {
        var tank = patrol(test, "t72b3", 12);
        var driver = controlled(tank);
        var ally = test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.ITALY).get(), 11, 3, 6);
        var enemy = test.spawn(ModEntities.TERRORIST.get(), 11, 3, 17);
        try {
            var registry = test.getLevel().registryAccess();
            var crush = ModDamageTypes.causeVehicleCrushDamage(registry, tank, driver);
            var strike = ModDamageTypes.causeVehicleStrikeDamage(registry, tank, driver);
            test.assertTrue(!ally.hurt(crush, 80) && !ally.hurt(strike, 80) && ally.getHealth() == ally.getMaxHealth(),
                    "Friendly collision hurt infantry");
            test.assertTrue(enemy.hurt(crush, 8) && enemy.getHealth() < enemy.getMaxHealth(), "Enemy crush suppressed");
            test.assertTrue(ally.hurt(enemy.damageSources().mobAttack(enemy), 2), "Normal combat damage suppressed");
            driver.stopRiding();
            test.assertTrue(!TankEscort.friendlyImpact(ally, strike), "Empty vehicle retained friendly protection");
            test.succeed();
        } finally {
            ally.discard();
            enemy.discard();
            driver.discard();
            remove(tank);
        }
    }
}
