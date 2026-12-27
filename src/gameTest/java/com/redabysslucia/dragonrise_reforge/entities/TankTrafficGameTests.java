package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.PeacekeeperEntity.Uniform;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

import static com.redabysslucia.dragonrise_reforge.entities.TankCrewGameTests.*;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class TankTrafficGameTests {
    static class Range {
        final GameTestHelper test;
        final List<ChunkPos> chunks = new ArrayList<>();
        final List<BlockPos> blocks = new ArrayList<>();

        Range(GameTestHelper test, int length) {
            this.test = test;
            for (int x = -12; x <= 51; x += 16) for (int z = -10; z <= length + 15; z += 16) {
                var pos = new ChunkPos(test.absolutePos(new BlockPos(x, 216, z)));
                if (test.getLevel().setChunkForced(pos.x, pos.z, true)) chunks.add(pos);
                test.getLevel().getChunk(pos.x, pos.z);
            }
            pad(-12, 34, -10, 27);
        }

        void pad(int x1, int x2, int z1, int z2) {
            for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
                var pos = new BlockPos(x, 216, z);
                test.setBlock(pos, Blocks.STONE);
                blocks.add(pos);
            }
        }

        void backstop() {
            // Bound the flight of shells that miss the far target in this elevated test arena.
            for (int x = -4; x <= 26; x++) for (int y = 210; y <= 232; y++) {
                var pos = new BlockPos(x, y, 107);
                test.setBlock(pos, Blocks.OBSIDIAN);
                blocks.add(pos);
            }
        }

        void close() {
            for (var pos : blocks) test.setBlock(pos, Blocks.AIR);
            for (var pos : chunks) test.getLevel().setChunkForced(pos.x, pos.z, false);
        }
    }

    private static CombatSenses senses(PatrolTankEntity tank) {
        return ((ArmedNpc)tank.getNthEntity(0)).combat().senses;
    }

    @GameTest(template = "dr_sbw_floor", batch = "support_wings", timeoutTicks = 260)
    public static void splitWings(GameTestHelper test) {
        var range = new Range(test, 110);
        range.pad(5, 17, 92, 107);
        range.backstop();
        var left = patrol(test, "t72b3", new BlockPos(4, 219, 8));
        var right = patrol(test, "leopard_1", new BlockPos(18, 219, 8));
        // Keep the target intact while the two hulls manoeuvre. Live fire has separate tests.
        left.getGunData("Cannon").ammo.set(0);
        right.getGunData("Cannon").ammo.set(0);
        var caller = test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.FRANCE).get(), 11, 218, 16);
        caller.setNoAi(true);
        var enemy = test.spawn(ModEntities.T55A.get(), 11, 219, 100);
        var rider = test.spawn(ModEntities.TERRORIST_DRIVER.get(), 11, 219, 99);
        rider.setNoAi(true);
        enemy.setInvulnerable(true);
        test.assertTrue(enemy.boardSeat(rider, 0), "Missing hostile tank crew");
        class Trial { int ticks; double x1, x2; boolean assigned, stable, engaged; }
        var trial = new Trial();
        test.onEachTick(() -> {
            left.getGunData("Cannon").ammo.set(0);
            right.getGunData("Cannon").ammo.set(0);
            if (++trial.ticks < 32) return;
            if (trial.ticks == 32 || trial.ticks == 59) {
                caller.combat().senses.requestHelp(rider);
                Vec3 a = senses(left).supportPost(rider), b = senses(right).supportPost(rider);
                boolean split = a != null && b != null && a.x < enemy.getX() - 55 && b.x > enemy.getX() + 55
                        && a.distanceTo(enemy.position()) > 75 && b.distanceTo(enemy.position()) > 75;
                if (trial.ticks == 32) {
                    trial.x1 = left.getX();
                    trial.x2 = right.getX();
                    trial.assigned = split;
                } else trial.stable = split;
            }
            trial.engaged |= ((PathfinderMob)left.getNthEntity(0)).getTarget() == rider
                    && ((PathfinderMob)right.getNthEntity(0)).getTarget() == rider;
            double dx1 = trial.x1 - left.getX(), dx2 = right.getX() - trial.x2;
            if (trial.ticks < 225 && !(trial.stable && trial.engaged && dx1 > 1 && dx2 > 1)) return;
            try {
                test.assertTrue(trial.assigned && trial.stable && trial.engaged && dx1 > 1 && dx2 > 1,
                        "Flank assignment=" + trial.assigned + "/" + trial.stable + " tracked=" + trial.engaged
                                + " travel=" + dx1 + "/" + dx2 + " yaw=" + left.getYRot() + "/" + right.getYRot()
                                + " hostile=" + enemy.position() + " alive=" + rider.isAlive());
                test.succeed();
            } finally {
                remove(left);
                remove(right);
                caller.discard();
                remove(enemy);
                range.close();
            }
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_reverse_traffic", timeoutTicks = 235)
    public static void reverseClearance(GameTestHelper test) {
        var range = new Range(test, 28);
        var lead = patrol(test, "t72b3", new BlockPos(11, 219, 18));
        var rear = patrol(test, "leopard_1", new BlockPos(11, 219, 10));
        var driver = (PathfinderMob)lead.getNthEntity(0);
        driver.setNoAi(true);
        var nav = new TankNavigator(driver);
        nav.start(lead);
        class Trial { int ticks; Vec3 start; boolean reverse; }
        var trial = new Trial();
        test.onEachTick(() -> {
            if (++trial.ticks < 30) return;
            if (trial.start == null) trial.start = rear.position();
            // The lead tank wants to reverse, but its rear clearance check is blocked.
            nav.duel(lead, lead.position().add(0, 0, 35), true);
            trial.reverse |= rear.backInputDown();
            Vec3 delta = rear.position().subtract(trial.start);
            if (trial.ticks < 199 && !(trial.reverse && delta.z < -1 && Math.abs(delta.x) > .5)) return;
            try {
                test.assertTrue(trial.reverse && delta.z < -1 && Math.abs(delta.x) > .5,
                        "Rear tank did not give way " + trial.reverse + " travel=" + delta + " yaw=" + rear.getYRot());
                test.succeed();
            } finally {
                remove(lead);
                remove(rear);
                range.close();
            }
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_gun_lane", timeoutTicks = 545)
    public static void clearGunLane(GameTestHelper test) {
        var range = new Range(test, 28);
        var rearPos = new BlockPos(11, 219, 2);
        var frontPos = new BlockPos(11, 219, 15);
        // The patrol function queries its summoned hull immediately. Forced terrain
        // can exist before the corresponding entity sections accept that query.
        AirRaidGameTests.onLoadedRange(test, test.absolutePos(rearPos), test.absolutePos(frontPos),
                range::close, () -> gunLaneTrial(range, rearPos, frontPos));
    }

    private static Runnable gunLaneTrial(Range range, BlockPos rearPos, BlockPos frontPos) {
        var test = range.test;
        var shooter = patrol(test, "amx56", rearPos);
        var front = patrol(test, "t72b3", frontPos);
        ((PathfinderMob)shooter.getNthEntity(0)).setNoAi(true);
        class Trial { int ticks; boolean blocked; }
        var trial = new Trial();
        return () -> {
            if (++trial.ticks < 32) return;
            Vec3 from = shooter.getShootPos("Cannon", 1);
            Vec3 point = from.add(0, 0, 55);
            shooter.reportAim(point);
            var lane = new TankTraffic.Lane(from, point);
            boolean inside = lane.contains(front.getX(), front.getY(), front.getZ());
            trial.blocked |= inside;
            if (trial.ticks < 240 && !(trial.blocked && !inside && Math.abs(front.getX() - from.x) > 5)) return;
            try {
                test.assertTrue(trial.blocked && !inside && Math.abs(front.getX() - from.x) > 5,
                        "Still blocking shot: " + front.position() + " from=" + from + " yaw=" + front.getYRot());
                var route = new TankRoute(front, 16, List.of(lane));
                var mid = new Vec3(from.x, front.getY(), front.getZ());
                test.assertTrue(!route.straight(mid.add(-7, 0, 0), mid.add(7, 0, 0)), "Planned across cannon lane");
                test.assertTrue(!lane.contains(from.x, from.y - 12, from.z + 8)
                        && !lane.contains(from.x, from.y, from.z - 8), "False lane behind gun or below bridge");
                test.succeed();
            } finally {
                remove(shooter);
                remove(front);
                range.close();
            }
        };
    }
}
