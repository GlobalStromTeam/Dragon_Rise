package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.AirRaidGameTests.TestField;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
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
public final class CivilianFollowMovementGameTests {
    private static final BlockPos START = new BlockPos(11, 25, 11);

    private static void arena(GameTestHelper test, Function<TestField, Runnable> trial) {
        var field = new TestField(test, START);
        field.fill(-18, -1, -18, 18, -1, 18, Blocks.STONE);
        field.player.setGameMode(GameType.CREATIVE);
        field.player.setPos(Vec3.atBottomCenterOf(field.origin.north()));
        AirRaidGameTests.onLoadedRange(test, field.origin.offset(-46, 0, -46), field.origin.offset(46, 0, 46),
                field::close, () -> trial.apply(field));
    }

    private static boolean following(TestField field, CivilianEntity mob) {
        return mob.isAlive() && field.player.getStringUUID().equals(mob.getFollowingPlayerId());
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_follow_pair", timeoutTicks = 550)
    public static void civilianFollowsAndWaits(GameTestHelper test) {
        arena(test, field -> {
            var man = test.spawn(ModEntities.CIVILIAN_MALE.get(), START.west());
            var woman = test.spawn(ModEntities.CIVILIAN_FEMALE.get(), START.east());
            woman.addTag("dr_mission");
            woman.addTag("dr_rescue_civilian");
            var owner = field.player;
            owner.interactOn(man, InteractionHand.MAIN_HAND);
            owner.interactOn(woman, InteractionHand.MAIN_HAND);
            owner.setPos(Vec3.atBottomCenterOf(field.origin.east(12)));
            return new Runnable() {
                int tick;
                boolean retained = true, firstStop, wandered;

                @Override public void run() {
                    tick++;
                    retained &= following(field, man) && following(field, woman);
                    if (tick == 85) {
                        firstStop = man.distanceTo(owner) < 4.5 && woman.distanceTo(owner) < 4.5;
                        owner.setPos(Vec3.atBottomCenterOf(field.origin.east(12).north(9)));
                    }
                    if (tick >= 165) {
                        for (var mob : new CivilianEntity[]{man, woman}) {
                            // Make the idle test independent of a random stroll roll.
                            if (tick == 165) mob.goalSelector.getAvailableGoals().forEach(goal -> {
                                if (goal.getGoal() instanceof RandomStrollGoal stroll) stroll.trigger();
                            });
                            wandered |= mob.distanceTo(owner) >= 4.5 || mob.goalSelector.getRunningGoals()
                                    .anyMatch(goal -> goal.getGoal() instanceof RandomStrollGoal);
                        }
                    }
                    if (tick < 215) return;
                    boolean passed = retained && firstStop && !wandered && woman.getTags().contains("dr_mission");
                    String report = "CIVILIAN FOLLOW pair retained=" + retained + " first=" + firstStop
                            + " wandered=" + wandered + " distances=" + man.distanceTo(owner) + "," + woman.distanceTo(owner);
                    System.out.println(report);
                    man.discard();
                    woman.discard();
                    field.close();
                    test.assertTrue(passed, report);
                    test.succeed();
                }
            };
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_follow_shelter", timeoutTicks = 640)
    public static void civilianSheltersThenRejoins(GameTestHelper test) {
        arena(test, field -> {
            field.fill(-3, 0, 4, 3, 3, 10, Blocks.STONE_BRICKS);
            field.fill(-2, 0, 5, 2, 2, 9, Blocks.AIR);
            var door = field.origin.south(4);
            var lower = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
            field.set(door, lower);
            field.set(door.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
            var mob = test.spawn(ModEntities.CIVILIAN_FEMALE.get(), START);
            field.player.interactOn(mob, InteractionHand.MAIN_HAND);
            var enemy = test.spawn(ModEntities.TERRORIST.get(), START.north(6));
            enemy.setNoAi(true);
            // The player stays on the dangerous side of the doorway. Following must yield to flight.
            field.player.setPos(Vec3.atBottomCenterOf(field.origin.north(10)));
            return new Runnable() {
                int tick, entered, exited, hidden;
                boolean retained = true;

                @Override public void run() {
                    tick++;
                    retained &= following(field, mob);
                    var pos = mob.position().subtract(Vec3.atBottomCenterOf(field.origin));
                    boolean inside = Math.abs(pos.x) < 2.5 && pos.z > 4.5 && pos.z < 9.5 && Math.abs(pos.y) < .1;
                    if (inside && entered == 0) entered = tick;
                    var state = test.getLevel().getBlockState(door);
                    if (inside && tick < 75 && state.is(Blocks.OAK_DOOR) && !state.getValue(DoorBlock.OPEN)
                            && !enemy.hasLineOfSight(mob)) hidden++;
                    if (tick == 75) enemy.discard();
                    if (entered > 0 && exited == 0 && pos.z < 3.5) exited = tick;
                    boolean joined = exited >= 155 && mob.distanceTo(field.player) < 4.5 && mob.onGround();
                    if (!joined && tick < 335) return;
                    boolean passed = retained && hidden >= 10 && joined;
                    String report = "CIVILIAN FOLLOW shelter retained=" + retained + " entered=" + entered
                            + " hidden=" + hidden + " exited=" + exited + " tick=" + tick + " pos=" + pos;
                    System.out.println(report);
                    mob.discard();
                    field.close();
                    test.assertTrue(passed, report);
                    test.succeed();
                }
            };
        });
    }
}
