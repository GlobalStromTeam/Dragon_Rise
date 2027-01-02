package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class RoofPursuitGameTests {
    private static final BlockPos START = new BlockPos(11, 24, 5);

    @GameTest(template = "dr_sbw_floor", batch = "roof_squad", timeoutTicks = 1050)
    public static void squad(GameTestHelper test) { tower(test, false); }

    @GameTest(template = "dr_sbw_floor", batch = "roof_reopen", timeoutTicks = 1050)
    public static void reopen(GameTestHelper test) { tower(test, true); }

    @GameTest(template = "dr_sbw_floor", batch = "roof_slab", timeoutTicks = 540)
    public static void slabApproach(GameTestHelper test) {
        var field = new AirRaidGameTests.TestField(test, START);
        field.fill(-4, -1, -2, 4, -1, 17, Blocks.STONE);
        field.fill(-3, 4, 11, 3, 4, 17, Blocks.STONE);
        for (int i = 0; i < 2; i++) {
            field.fill(-1, i, 4 + 2*i, 1, i, 4 + 2*i, Blocks.STONE_SLAB);
            field.fill(-1, i, 5 + 2*i, 1, i, 5 + 2*i, Blocks.STONE);
        }
        for (int i = 0; i < 3; i++) for (int x = -1; x <= 1; x++)
            field.set(field.origin.offset(x, 2+i, 8+i),
                    Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
        field.player.setPos(Vec3.atBottomCenterOf(field.origin.offset(0, 5, 16)));
        AirRaidGameTests.onLoadedRange(test, field.origin, field.origin.south(17), field::close, () -> {
            var npc = test.spawn(ModEntities.TERRORIST.get(), START);
            return () -> {
                boolean arrived = npc.onGround() && npc.getY() == field.origin.getY() + 5;
                if (!arrived && npc.tickCount < 240) return;
                String result = "ROOF slabs tick=" + npc.tickCount + " pos=" + npc.position();
                System.out.println(result);
                npc.discard();
                field.close();
                test.assertTrue(arrived, result);
                test.succeed();
            };
        });
    }

    private static void tower(GameTestHelper test, boolean blocked) {
        var field = new AirRaidGameTests.TestField(test, START);
        field.fill(-7, -1, -4, 7, -1, 16, Blocks.STONE);
        field.fill(-5, 0, 4, 5, 14, 15, Blocks.STONE_BRICKS);
        field.fill(-1, 0, 4, 0, 2, 4, Blocks.AIR);
        // Three flights alternating south, north, south. Each turn crosses a level landing.
        for (int flight = 0; flight < 3; flight++) {
            int y = flight * 5;
            boolean back = flight == 1;
            int x = back ? -2 : 1;
            field.fill(-4, y, 5, 4, y+3, 14, Blocks.AIR);
            field.fill(x, y+4, 7, x+1, y+4, 11, Blocks.AIR);
            var step = Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(StairBlock.FACING, back ? Direction.NORTH : Direction.SOUTH);
            for (int i = 0; i < 5; i++) for (int lane = 0; lane < 2; lane++)
                field.set(field.origin.offset(x+lane, y+i, back ? 11-i : 7+i), step);
        }
        if (blocked) field.fill(-2, 9, 7, -1, 9, 11, Blocks.STONE);
        field.player.setPos(Vec3.atBottomCenterOf(field.origin.offset(-3, 15, 6)));
        AirRaidGameTests.onLoadedRange(test, field.origin.west(7).north(4), field.origin.east(7).south(16),
                field::close, () -> trial(field, blocked));
    }

    private static Runnable trial(AirRaidGameTests.TestField field, boolean blocked) {
        var test = field.test;
        var units = new TerroristEntity[blocked ? 1 : 6];
        for (int i = 0; i < units.length; i++) {
            units[i] = test.spawn(blocked ? ModEntities.TERRORIST_BOMBER.get() : ModEntities.TERRORIST.get(),
                    START.offset(i % 3 - 1, 0, -(i / 3) * 2));
            if (!blocked) units[i].addTag(i % 2 == 0 ? "dr_def_unit" : "dr_danger_raid");
        }
        return new Runnable() {
            final int[] stages = new int[units.length];
            int tick;
            boolean breached;

            @Override public void run() {
                tick++;
                if (blocked && tick == 121) {
                    field.fill(-2, 9, 7, -1, 9, 11, Blocks.AIR);
                    for (int x = -2; x <= -1; x++) field.set(field.origin.offset(x, 9, 7),
                            Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
                }
                int reached = 0;
                for (int i = 0; i < units.length; i++) {
                    var npc = units[i];
                    var pos = npc.position().subtract(Vec3.atBottomCenterOf(field.origin));
                    if (blocked && tick <= 120 && (pos.y >= 10 || !npc.isAlive())) breached = true;
                    if (stages[i] == 0 && pos.z > 4.5 && pos.y < 1) stages[i]++;
                    if (stages[i] == 1 && pos.y >= 5 && pos.z > 10) stages[i]++;
                    if (stages[i] == 2 && pos.y >= 10 && pos.z < 8) stages[i]++;
                    if (stages[i] == 3 && pos.y == 15 && npc.onGround() && npc.hasLineOfSight(field.player)) stages[i]++;
                    if (stages[i] == 4) reached++;
                }
                if (reached < units.length && tick < 700) return;
                String result = "ROOF blocked=" + blocked + " tick=" + tick + " stages=" + Arrays.toString(stages)
                        + " breached=" + breached + " playerAlive=" + field.player.isAlive();
                System.out.println(result);
                for (var npc : units) npc.discard();
                boolean ok = !breached && reached == units.length && field.player.isAlive();
                field.close();
                test.assertTrue(ok, result);
                test.succeed();
            }
        };
    }
}
