package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.AirRaidGameTests.TestField;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.function.Function;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class CivilianEscapeGameTests {
    private static final BlockPos START = new BlockPos(11, 25, 11);

    private static void arena(GameTestHelper test, Function<TestField, Runnable> trial) {
        var field = new TestField(test, START);
        field.fill(-20, -1, -20, 20, -1, 20, Blocks.STONE);
        field.player.setGameMode(GameType.SPECTATOR);
        field.player.setPos(Vec3.atBottomCenterOf(field.origin.south(5).east(2)));
        // Include the navigation region (follow range + 8) and the first ten blocks of flight.
        AirRaidGameTests.onLoadedRange(test, field.origin.offset(-42, 0, -42), field.origin.offset(42, 0, 42),
                field::close, () -> trial.apply(field));
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_help", timeoutTicks = 420)
    public static void civilianSeeksHelp(GameTestHelper test) {
        arena(test, field -> {
            var mob = test.spawn(ModEntities.CIVILIAN_MALE.get(), START);
            // Leave the escape goal untouched. Ordinary wandering could move the starting point during the control phase.
            mob.goalSelector.removeAllGoals(goal -> goal instanceof RandomStrollGoal);
            var sniper = test.spawn(ModEntities.TERRORIST_SNIPER.get(), START.north(6));
            var ally = test.spawn(ModEntities.TERRORIST_DRIVER.get(), START.west(4));
            var guard = test.spawn(ModEntities.PEACEKEEPERS.get(PeacekeeperEntity.Uniform.CHINA).get(), START.east(4));
            sniper.setNoAi(true);
            ally.setNoAi(true);
            guard.setNoAi(true);
            sniper.addTag("dr_passive");
            var board = test.getLevel().getScoreboard();
            var team = board.addPlayerTeam("civilian_test");
            board.addPlayerToTeam(mob.getScoreboardName(), team);
            board.addPlayerToTeam(ally.getScoreboardName(), team);
            var calls = CivilianVoiceGameTests.listen(mob, "help");
            return new Runnable() {
                int tick, fled, called;
                boolean attacked;

                @Override public void run() {
                    tick++;
                    if (fled == 0 && mob.goalSelector.getRunningGoals()
                            .anyMatch(g -> g.getGoal() instanceof CivilianEscapeGoal)) fled = tick;
                    if (called == 0 && calls.get() > 0) called = tick;
                    attacked |= mob.getTarget() != null;
                    // Only the hostile's orders change. A spectator must not draw a call for help.
                    if (tick == 36) sniper.removeTag("dr_passive");
                    if (tick == 54) field.player.setGameMode(GameType.CREATIVE);
                    if (tick < 104) return;

                    boolean passed = fled > 36 && fled <= 54 && called > 54 && calls.get() == 1
                            && !attacked && mob.distanceTo(sniper) > 11 && mob.onGround();
                    String result = "CIVILIAN HELP flee=" + fled + " call=" + called + " total=" + calls
                            + " attacked=" + attacked + " distance=" + mob.distanceTo(sniper);
                    System.out.println(result);
                    CivilianVoiceGameTests.stopListening(mob);
                    board.removePlayerTeam(team);
                    mob.discard();
                    sniper.discard();
                    ally.discard();
                    guard.discard();
                    field.close();
                    test.assertTrue(passed, result);
                    test.succeed();
                }
            };
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_door", timeoutTicks = 420)
    public static void civilianEntersAndClosesDoor(GameTestHelper test) {
        arena(test, field -> house(field, true));
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_sealed", timeoutTicks = 420)
    public static void civilianAvoidsSealedRoom(GameTestHelper test) {
        arena(test, field -> house(field, false));
    }

    private static Runnable house(TestField field, boolean entrance) {
        var test = field.test;
        field.fill(-3, 0, 4, 3, 3, 10, Blocks.STONE_BRICKS);
        field.fill(-2, 0, 5, 2, 2, 9, Blocks.AIR);
        var door = field.origin.south(4);
        if (entrance) {
            var lower = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
            field.set(door, lower);
            field.set(door.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        }
        var mob = test.spawn(ModEntities.CIVILIAN_FEMALE.get(), START);
        var enemy = test.spawn(entrance ? ModEntities.TERRORIST.get() : ModEntities.TERRORIST_ANTI_TANK.get(), START.north(6));
        enemy.setNoAi(true);
        var start = Vec3.atBottomCenterOf(field.origin);
        return new Runnable() {
            int tick, opened, inside, hidden;
            boolean reachable;

            @Override public void run() {
                tick++;
                var pos = mob.position().subtract(start);
                var path = mob.getNavigation().getPath();
                if (path != null && path.canReach() && mob.goalSelector.getRunningGoals()
                        .anyMatch(g -> g.getGoal() instanceof CivilianEscapeGoal)) reachable = true;
                var state = test.getLevel().getBlockState(door);
                boolean open = state.is(Blocks.OAK_DOOR) && state.getValue(DoorBlock.OPEN);
                if (opened == 0 && open) opened = tick;
                boolean indoors = Math.abs(pos.x) < 2.5 && pos.z > 4.5 && pos.z < 9.5 && Math.abs(pos.y) < .1;
                if (indoors && inside == 0) inside = tick;
                if (indoors && state.is(Blocks.OAK_DOOR) && !open && !enemy.hasLineOfSight(mob)) hidden++;
                else hidden = 0;
                boolean passed = reachable && mob.onGround() && (entrance
                        ? opened > 0 && inside > opened && hidden >= 20
                        : inside == 0 && pos.horizontalDistance() > 7 && mob.distanceTo(enemy) > 11);
                if (!passed && tick < 110) return;
                String result = "CIVILIAN HOUSE door=" + entrance + " tick=" + tick + " opened=" + opened
                        + " entered=" + inside + " hidden=" + hidden + " reachable=" + reachable + " pos=" + pos;
                System.out.println(result);
                mob.discard();
                enemy.discard();
                field.close();
                test.assertTrue(passed, result);
                test.succeed();
            }
        };
    }
}
