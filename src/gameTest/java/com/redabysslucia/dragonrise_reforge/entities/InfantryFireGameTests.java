package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.FireMode;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.atsuishio.superbwarfare.tools.ActionTickClock;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class InfantryFireGameTests {
    @GameTest(template = "dr_sbw_floor", batch = "rifle_close", timeoutTicks = 595)
    public static void close(GameTestHelper test) { exercise(test, 12, false, false); }

    @GameTest(template = "dr_sbw_floor", batch = "rifle_close_wall", timeoutTicks = 595)
    public static void closeCover(GameTestHelper test) { exercise(test, 12, true, false); }

    @GameTest(template = "dr_sbw_floor", batch = "rifle_far", timeoutTicks = 595)
    public static void far(GameTestHelper test) { exercise(test, 36, false, false); }

    @GameTest(template = "dr_sbw_floor", batch = "rifle_far_wall", timeoutTicks = 595)
    public static void farCover(GameTestHelper test) { exercise(test, 36, true, false); }

    @GameTest(template = "dr_sbw_floor", batch = "rifle_semi", timeoutTicks = 595)
    public static void semi(GameTestHelper test) { exercise(test, 12, false, true); }

    // Keep these comparisons on the same default loadout even when the spawn pool contains other guns.
    static MobGunData rifle(TerroristEntity soldier) {
        return InfantryLoadoutGameTests.equip(soldier, "rifleman");
    }

    // The wall trials compare routes and sight. A randomly selected bolt-action pair
    // can get just three attempts between rounding the corner and the time limit.
    static MobGunData wallLoadout(TerroristEntity soldier, boolean reinforcement) {
        var data = InfantryLoadoutGameTests.equip(soldier, reinforcement ? "support" : "rifleman");
        seedSpread(soldier, reinforcement ? 1226L : 1225L);
        return data;
    }

    static void seedSpread(PathfinderMob soldier, long seed) {
        // Keep SBW's spread and the live damage check. Other AI tasks consume random
        // numbers as they move, so seeding the whole mob does not repeat a burst.
        var combat = soldier.goalSelector.getAvailableGoals().stream().map(g -> g.getGoal())
                .filter(InfantryCombatGoal.class::isInstance).map(InfantryCombatGoal.class::cast)
                .findFirst().orElseThrow();
        combat.spreadRandom = RandomSource.create(seed);
    }

    private static void exercise(GameTestHelper test, int range, boolean pillar, boolean semi) {
        var field = new AirRaidGameTests.TestField(test, new BlockPos(11, 7, 11));
        field.fill(-14, -1, -14, 14, -1, 41, Blocks.STONE);
        if (pillar) field.fill(2, 0, 4, 2, 2, 4, Blocks.STONE);
        AirRaidGameTests.onLoadedRange(test, field.origin, field.origin.south(range), field::close,
                () -> trial(field, range, pillar, semi));
    }

    private static Runnable trial(AirRaidGameTests.TestField field, int range, boolean pillar, boolean semi) {
        var test = field.test;
        var player = field.player;
        var pos = Vec3.atBottomCenterOf(field.origin.south(range));
        player.setPos(pos);
        var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 7, 11);
        var data = rifle(npc);
        var gun = data.gunData();
        if (semi) gun.selectedFireMode.set(0);
        var log = new ArrayList<Integer>();
        int mag = gun.ammo.get(), reserve = gun.countBackupAmmo(npc);
        boolean checkReload = !semi && (range == 12 || !pillar);
        int duration = gun.get(GunProp.EMPTY_RELOAD_TIME);
        var trial = new Object() {
            int seen = -1, empty = -1, previous = mag, hits, exposed;
            int remaining = duration, ready = -1;
            boolean reload, covered;
            String mismatch;
        };
        return () -> {
            if (player.getHealth() < 1000) trial.hits++;
            int rounds = gun.ammo.get();
            if (rounds < trial.previous || trial.previous == 0 && rounds == mag - 1) log.add(npc.tickCount);
            trial.previous = rounds;
            player.setHealth(1000);
            player.setPos(pos);
            player.setDeltaMovement(Vec3.ZERO);
            if (npc.getTarget() == player && trial.seen < 0) trial.seen = npc.tickCount;
            trial.covered |= npc.combat().movement.usingCover();
            if (trial.empty > 0 && trial.exposed == 0 && npc.combat().movement.peeking()
                    && CombatSenses.clear(npc, npc.getEyePosition(), CombatSenses.aimPoint(player)))
                trial.exposed = npc.tickCount;
            if (gun.ammo.get() == 0 && trial.empty < 0) trial.empty = npc.tickCount;
            trial.reload |= gun.reloading();
            // The next AI tick requests a reload. From the tick after that, SBW
            // advances one or more action steps and finishes when the timer reaches 1.
            // Check the actual countdown even if a slow server tick advances several steps.
            if (checkReload && trial.empty > 0 && npc.tickCount > trial.empty + 1 && trial.ready < 0) {
                trial.remaining -= ActionTickClock.INSTANCE.getBudget();
                boolean due = trial.remaining <= 1;
                int expected = due ? 0 : trial.remaining;
                if (due) trial.ready = npc.tickCount;
                if (trial.mismatch == null && (gun.reload.time() != expected || (rounds > 0) != due))
                    trial.mismatch = "tick=" + npc.tickCount + " expected=" + expected
                            + " remaining=" + gun.reload.time() + " ammo=" + rounds;
            }
            if (npc.tickCount < 285 && log.size() < mag + 3) return;
            System.out.println("RIFLE d=" + range + " pillar=" + pillar + " mode=" + gun.selectedFireModeInfo().mode
                    + " aim=" + data.getAimTime() + " mag=" + mag + " seen=" + trial.seen + " covered=" + trial.covered
                    + " empty=" + trial.empty + " reload=" + trial.reload + " spare=" + reserve + "->" + gun.countBackupAmmo(npc)
                    + " duration=" + duration + " ready=" + trial.ready
                    + " exposed=" + trial.exposed + " hits=" + trial.hits + " shots=" + log);
            int backup = gun.countBackupAmmo(npc);
            npc.discard();
            field.close();
            test.assertTrue(trial.seen > 0 && log.size() > 3, "No engagement");
            test.assertTrue(gun.selectedFireModeInfo().mode == (semi ? FireMode.SEMI : FireMode.AUTO), "Selector changed");
            if (range == 12 || !pillar) {
                int delay = log.get(0) - trial.seen + 1;
                test.assertTrue(delay == (range == 12 ? 5 : data.getAimTime()), "Aim delay " + delay);
                int step = (int)Math.ceil(1200.0 / (gun.get(GunProp.RPM) * gun.get(GunProp.RPM_MULTIPLIER))
                        + (semi ? data.getSemiFireInterval() / 50.0 : 0));
                test.assertTrue(gun.get(GunProp.RPM) == 600, "AK RPM override still installed");
                for (int i = 1; i < Math.min(mag, log.size()); i++)
                    test.assertTrue(log.get(i) - log.get(i - 1) == step, "Unexpected cadence " + log);
                if (checkReload) {
                    test.assertTrue(log.size() >= mag + 3, "No sustained fire after reload " + log);
                    test.assertTrue(trial.mismatch == null, "Reload countdown " + trial.mismatch);
                    test.assertTrue(duration == 64 && trial.reload && backup == reserve - mag
                            && trial.empty == log.get(mag - 1) && log.get(mag) == trial.ready,
                            "Magazine/reload ready=" + trial.ready + " fired=" + log.get(mag));
                    for (int i = mag + 1; i < mag + 3; i++)
                        test.assertTrue(log.get(i) - log.get(i - 1) == step, "Post-reload cadence " + log);
                }
                if (range == 12 && pillar && !semi)
                    test.assertTrue(trial.exposed > trial.empty && log.get(mag) - trial.exposed >= 0
                            && log.get(mag) - trial.exposed <= 3, "Exposed too early during reload " + trial.exposed);
            } else test.assertTrue(trial.covered, "Long-range cover disabled");
            if (range == 12) test.assertTrue(trial.hits > 0, "Never hit the player");
            test.succeed();
        };
    }
    @GameTest(template = "dr_sbw_floor", batch = "rifle_crossing_short", timeoutTicks = 380)
    public static void briefCrossing(GameTestHelper test) { crossing(test, 36, 4); }

    @GameTest(template = "dr_sbw_floor", batch = "rifle_crossing_long", timeoutTicks = 380)
    public static void longCrossing(GameTestHelper test) { crossing(test, 36, 5); }

    @GameTest(template = "dr_sbw_floor", batch = "rifle_crossing_wait", timeoutTicks = 380)
    public static void prolongedCrossing(GameTestHelper test) { crossing(test, 36, 12); }

    @GameTest(template = "dr_sbw_floor", batch = "rifle_crossing_close", timeoutTicks = 380)
    public static void closeCrossing(GameTestHelper test) { crossing(test, 12, 4); }

    private static void crossing(GameTestHelper test, int range, int gap) {
        var field = new AirRaidGameTests.TestField(test, new BlockPos(11, 7, 11));
        field.fill(-5, -1, -2, 5, -1, range + 1, Blocks.STONE);
        AirRaidGameTests.onLoadedRange(test, field.origin, field.origin.south(range), field::close,
                () -> crossingTrial(field, range, gap));
    }

    private static Runnable crossingTrial(AirRaidGameTests.TestField field, int range, int gap) {
        var test = field.test;
        field.player.setPos(Vec3.atBottomCenterOf(field.origin.south(range)));
        var rear = test.spawn(ModEntities.TERRORIST.get(), 11, 7, 11);
        // Isolate the trigger from the separate test of the two soldiers' sidesteps.
        rear.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        var data = wallLoadout(rear, true);
        var gun = data.gunData();
        int initial = gun.ammo.get(), aim = range == 12 ? 5 : data.getAimTime();
        int expected = gap <= 4 ? aim + gap : 2 * aim - 1 + gap;
        var state = new Object() { int ticks, seen, blocked; TerroristEntity ally; };
        return () -> {
            if (state.seen == 0 && rear.getTarget() == field.player) state.seen = rear.tickCount;
            int elapsed = state.seen == 0 ? 0 : rear.tickCount - state.seen + 1;
            // Enter the lane just before the first shot would be due.
            if (elapsed == aim - 1 && state.ally == null) {
                state.ally = test.spawn(ModEntities.TERRORIST.get(), 11, 7, 16);
                state.ally.setNoAi(true);
            }
            if (state.ally != null && !state.ally.isRemoved()) {
                if (elapsed > aim - 1 && FireLanes.blocked(rear, rear.getEyePosition(),
                        CombatSenses.aimPoint(field.player), 0)) state.blocked++;
                if (elapsed == aim - 1 + gap) state.ally.discard();
            }
            int used = initial - gun.ammo.get();
            if (++state.ticks < 90 && used == 0 && elapsed < expected) return;
            String result = "RIFLE CROSSING gap=" + gap + " d=" + range + " blocked=" + state.blocked + " aim=" + aim
                    + " expected=" + expected + " elapsed=" + elapsed + " used=" + used;
            System.out.println(result);
            if (state.ally != null && !state.ally.isRemoved()) state.ally.discard();
            rear.discard();
            field.close();
            test.assertTrue(state.blocked == gap && elapsed == expected && used == 1, result);
            test.succeed();
        };
    }

    @GameTest(template = "dr_sbw_floor", batch = "rifle_clearance", timeoutTicks = 155)
    public static void clearance(GameTestHelper test) {
        var p = AirRaidGameTests.player(test);
        var origin = test.absolutePos(new BlockPos(11, 3, 4));
        for (int x = -6; x <= 6; x++) for (int z = -2; z <= 16; z++)
            test.getLevel().setBlock(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
        var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 3, 4);
        var gun = rifle(npc).gunData();
        npc.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        var state = new Object() { int rounds, t; TerroristEntity friend; };
        p.setPos(Vec3.atBottomCenterOf(origin.south(12)));
        test.onEachTick(() -> {
            int t = ++state.t;
            if (t == 20 || t == 50) {
                if (t == 20) {
                    state.rounds = gun.ammo.get();
                    test.assertTrue(state.rounds < 30 && state.rounds > 0, "Not firing before obstruction");
                } else test.assertTrue(gun.ammo.get() == state.rounds, "Fired through wall");
                for (int x = -2; x <= 2; x++) for (int y = 0; y < 4; y++)
                    test.getLevel().setBlock(origin.offset(x, y, 5),
                            (t == 20 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
                if (t == 50) {
                    state.friend = test.spawn(ModEntities.TERRORIST.get(), 11, 3, 9);
                    state.friend.setNoAi(true);
                }
            }
            if (t == 80) {
                test.assertTrue(gun.ammo.get() == state.rounds, "Fired through teammate");
                state.friend.discard();
            }
            if (t == 104) {
                test.assertTrue(gun.ammo.get() < state.rounds, "Did not resume after clearance");
                p.setGameMode(GameType.CREATIVE);
                state.rounds = gun.ammo.get();
            }
            if (t == 132) {
                test.assertTrue(gun.ammo.get() == state.rounds, "Continued after invalidation");
                npc.discard();
                AirRaidGameTests.remove(p);
                System.out.println("RIFLE wall, teammate, resumption and creative checks passed");
                test.succeed();
            }
        });
    }
}
