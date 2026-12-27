package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.atsuishio.superbwarfare.entity.projectile.ProjectileEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class GroundPursuitWallGameTests {
    // Separate batches prevent the two squads from acquiring each other's player.
    // Each additional encounter is mandatory, including the first attempt.
    @GameTestGenerator
    public static List<TestFunction> repeatApproaches() {
        var tests = new ArrayList<TestFunction>();
        int repeats = Integer.getInteger("dragonrise.wallRepeats", 0);
        String template = Dragonrise_reforge.MODID + ":dr_sbw_floor";
        for (int i = 0; i < repeats; i++) {
            String foot = "pursuit_foot_" + i, wall = "pursuit_ground_wall_" + i;
            tests.add(new TestFunction(foot, foot, template, 525, 10L, true, RaidPursuitGameTests::wall));
            tests.add(new TestFunction(wall, wall, template, 545, 10L, true,
                    GroundPursuitWallGameTests::groundWallStillApproaches));
        }
        return tests;
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_ground_wall", timeoutTicks = 545)
    public static void groundWallStillApproaches(GameTestHelper test) {
        approach(test, true, 250);
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_corner", timeoutTicks = 320)
    public static void shareCorner(GameTestHelper test) {
        var field = new AirRaidGameTests.TestField(test, new BlockPos(11, 8, 11));
        field.fill(-7, -1, -3, 7, -1, 41, Blocks.STONE);
        // The only exposed step for both soldiers is on the same side of the wall.
        field.fill(-7, 0, 2, -1, 3, 2, Blocks.STONE);
        AirRaidGameTests.onLoadedRange(test, field.origin.west(7), field.origin.east(7).south(40),
                field::close, () -> () -> checkCorner(field));
    }

    private static void checkCorner(AirRaidGameTests.TestField field) {
        var test = field.test;
        field.player.setPos(Vec3.atBottomCenterOf(field.origin.south(40)));
        var front = test.spawn(ModEntities.TERRORIST.get(), 11, 8, 12);
        var rear = test.spawn(ModEntities.TERRORIST.get(), 11, 8, 11);
        try {
            // Both spawn on the stone floor. Navigation requires a ground contact.
            front.setOnGround(true);
            rear.setOnGround(true);
            // Make the two lane checks coincide, independent of entity ID and tick order.
            front.tickCount = 30 + Math.floorMod(front.getId(), 6);
            rear.tickCount = 30;
            front.combat().senses.tick();
            rear.combat().senses.tick();
            var target = CombatSenses.aimPoint(field.player);
            test.assertTrue(front.getTarget() == field.player && rear.getTarget() == field.player
                    && FireLanes.crosses(rear, front.position())
                    && FireLanes.blocked(rear, rear.getEyePosition(), target, 0), "Missing corner conflict");
            boolean forward = separateSteps(front, rear, target, true);
            boolean reverse = separateSteps(front, rear, target, false);
            test.assertTrue(forward && reverse, "Shared firing lane after sidestep");
        } finally {
            front.discard();
            rear.discard();
            field.close();
        }
        test.succeed();
    }

    private static boolean separateSteps(TerroristEntity front, TerroristEntity rear, Vec3 target, boolean frontFirst) {
        var a = front.combat().movement;
        var b = rear.combat().movement;
        a.reset();
        b.reset();
        if (frontFirst) a.tick(target, false, true, false, true);
        b.tick(target, false, true, true, true);
        if (!frontFirst) a.tick(target, false, true, false, true);
        var first = plannedFeet(front);
        var second = plannedFeet(rear);
        double frontStep = first.x - front.getX(), rearStep = second.x - rear.getX();
        System.out.println("RAID CORNER frontFirst=" + frontFirst + " front=" + frontStep + " rear=" + rearStep);
        return frontStep >= 0 && rearStep >= 0 && Math.abs(frontStep - rearStep) >= 1.5;
    }

    private static Vec3 plannedFeet(TerroristEntity soldier) {
        var path = soldier.getNavigation().getPath();
        return path == null || path.isDone() ? soldier.position() : Vec3.atBottomCenterOf(path.getTarget());
    }

    static void approach(GameTestHelper test, boolean clearLane, int deadline) {
        var field = new AirRaidGameTests.TestField(test, new BlockPos(11, 8, 11));
        field.fill(-22, -1, -14, 22, -1, 61, Blocks.STONE);
        if (clearLane) field.fill(-5, 0, 5, 10, 10, 60, Blocks.AIR);
        field.fill(-4, 0, 15, 4, 4, 15, Blocks.STONE);
        // Loading is not pursuit time. Keep both original engagement deadlines.
        AirRaidGameTests.onLoadedRange(test, field.origin.west(12), field.origin.east(12).south(55),
                field::close, () -> trial(field, clearLane, deadline));
    }

    // Sample both soldiers before a timeout, while contacts and paths still exist.
    // Positions are horizontal offsets from the starting tile, in tenths of a block.
    private static void sample(StringBuilder trace, AirRaidGameTests.TestField field, TerroristEntity mob) {
        var point = CombatSenses.aimPoint(field.player);
        var pos = mob.position().subtract(Vec3.atBottomCenterOf(field.origin));
        var movement = mob.combat().movement;
        var path = mob.getNavigation().getPath();
        trace.append(" [").append(Math.round(10 * pos.x)).append(',').append(Math.round(10 * pos.z))
                .append(mob.getTarget() == field.player ? " player" : mob.getTarget() == null ? " none" : " other")
                .append(!CombatSenses.clear(mob, mob.getEyePosition(), point) ? " hidden"
                        : FireLanes.blocked(mob, mob.getEyePosition(), point, 0) ? " blocked" : " clear");
        if (mob.combat().senses.rally() != null) trace.append(" rally");
        if (mob.disperse.active()) trace.append(" dispersing");
        if (movement.cover() != null) trace.append(movement.peeking() ? " peek=" : " cover=")
                .append(movement.cover().getX() - field.origin.getX());
        if (path != null && !path.isDone()) trace.append(" to=").append(path.getTarget().getX() - field.origin.getX())
                .append(',').append(path.getTarget().getZ() - field.origin.getZ());
        trace.append(']');
    }

    private static Runnable trial(AirRaidGameTests.TestField field, boolean clearLane, int deadline) {
        var test = field.test;
        var p = field.player;
        p.setPos(Vec3.atBottomCenterOf(field.origin.south(55)));
        var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 8, 11);
        var gun = InfantryFireGameTests.wallLoadout(npc, false).gunData();
        int initial = gun.ammo.get();
        test.assertTrue(!BattleOrders.directed(npc) && BattleOrders.destination(npc) == null, "Ordinary NPC redirected");
        npc.addTag("dr_def_unit");
        test.assertTrue(BattleOrders.issue(npc, "attack", p, null, 0), "Missing initial order");
        var state = new Object() {
            int tick, seen, other, firstShot, extraShot, extraInitial, hit;
            TerroristEntity extra;
            MobGunData support;
            final StringBuilder trace = new StringBuilder();
        };
        return () -> {
            int t = ++state.tick;
            if (state.seen == 0 && npc.getTarget() == p) state.seen = t;
            if (state.firstShot == 0 && gun.ammo.get() < initial) state.firstShot = t;
            if (t == 18) {
                test.assertTrue(!CombatSenses.clear(npc, npc.getEyePosition(), p.getEyePosition())
                                && state.seen == 0 && state.firstShot == 0 && p.getHealth() == p.getMaxHealth(),
                        "Engaged through a ground-floor wall");
                state.extra = test.spawn(ModEntities.TERRORIST.get(), 12, 8, 11);
                state.support = InfantryFireGameTests.wallLoadout(state.extra, true);
                state.extraInitial = state.support.gunData().ammo.get();
                state.extra.addTag("dr_danger_raid");
            }
            if (state.extra == null) return;
            if (t % 10 == 0) {
                state.trace.append(' ').append(t);
                sample(state.trace, field, npc);
                sample(state.trace, field, state.extra);
            }
            if (state.other == 0 && state.extra.getTarget() == p) state.other = t;
            if (state.extraShot == 0 && state.support.gunData().ammo.get() < state.extraInitial) state.extraShot = t;
            if (state.hit == 0 && p.getHealth() < p.getMaxHealth() && p.getLastDamageSource() != null
                    && p.getLastDamageSource().getDirectEntity() instanceof ProjectileEntity round
                    && (round.getOwner() == npc || round.getOwner() == state.extra)) state.hit = t;
            boolean approached = state.seen > 18 && state.other > 18
                    && state.firstShot >= state.seen && state.extraShot >= state.other
                    && state.hit >= Math.min(state.firstShot, state.extraShot)
                    && npc.distanceTo(p) < 51 && state.extra.distanceTo(p) < 51;
            if (t < deadline && !approached) return;
            String result = (clearLane ? "RAID WALL" : "RAID FOOT") + " t=" + t + " limit=" + deadline
                    + " seen=" + state.seen + "/" + state.other + " shot=" + state.firstShot + "/" + state.extraShot
                    + " hit=" + state.hit + " HP=" + p.getHealth() + " pos=" + npc.position() + "/" + state.extra.position();
            System.out.println(result);
            if (t >= 190 || !approached) System.out.println("RAID TRACE" + state.trace);
            npc.discard();
            state.extra.discard();
            field.close();
            test.assertTrue(approached, result);
            test.succeed();
        };
    }
}
