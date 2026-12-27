package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class UpstairsPursuitGameTests {
    private static final BlockPos START = new BlockPos(11, 25, 4);

    @GameTest(template = "dr_sbw_floor", batch = "upstairs_hidden", timeoutTicks = 700)
    public static void behindClosedDoor(GameTestHelper test) { house(test, false); }

    @GameTest(template = "dr_sbw_floor", batch = "upstairs_escape", timeoutTicks = 700)
    public static void followUpStairs(GameTestHelper test) { house(test, true); }

    @GameTest(template = "dr_sbw_floor", batch = "upstairs_orders")
    public static void hiddenPlayerOrders(GameTestHelper test) {
        var field = new AirRaidGameTests.TestField(test, START);
        field.fill(-4, 0, 4, 4, 5, 4, Blocks.STONE);
        var npc = test.spawn(ModEntities.TERRORIST_SNIPER.get(), START);
        var decoy = test.spawn(ModEntities.PEACEKEEPERS.get(PeacekeeperEntity.Uniform.CHINA).get(), START.east(3));
        var board = test.getLevel().getScoreboard();
        var team = board.addPlayerTeam("upstairs");
        var player = field.player;
        var senses = npc.combat().senses;
        try {
            player.setPos(Vec3.atBottomCenterOf(field.origin.south(8)));
            test.assertTrue(!npc.hasLineOfSight(player) && npc.hasLineOfSight(decoy), "Bad sight lines");
            senses.tick();
            test.assertTrue(senses.pursued() == player && npc.getTarget() == null, "Decoy stole the player route");
            board.addPlayerToTeam(npc.getScoreboardName(), team);
            board.addPlayerToTeam(player.getScoreboardName(), team);
            senses.tick();
            test.assertTrue(senses.pursued() == null, "Kept an allied player");
            board.removePlayerFromTeam(player.getScoreboardName(), team);
            for (var mode : new GameType[]{GameType.CREATIVE, GameType.SPECTATOR}) {
                player.setGameMode(mode);
                npc.tickCount += 30;
                senses.tick();
                test.assertTrue(senses.pursued() == null, "Pursued " + mode);
            }
            player.setGameMode(GameType.SURVIVAL);
            BattleOrders.issue(npc, "attack", decoy, null, 0);
            senses.tick();
            test.assertTrue(senses.pursued() == null && npc.getTarget() == decoy, "Ignored explicit attack");
            BattleOrders.issue(npc, "attack", player, null, 0);
            senses.tick();
            test.assertTrue(senses.pursued() == player && npc.getTarget() == null, "Missed new order");
            BattleOrders.issue(npc, "hold", null, null, 0);
            senses.tick();
            test.assertTrue(senses.pursued() == null, "Ignored hold");
        } finally {
            board.removePlayerTeam(team);
            npc.discard();
            decoy.discard();
            field.close();
        }
        test.succeed();
    }

    private static void house(GameTestHelper test, boolean escape) {
        var field = new AirRaidGameTests.TestField(test, START);
        field.fill(-5, -1, -2, 5, -1, 15, Blocks.STONE);
        field.fill(-5, 0, 4, 5, 9, 15, Blocks.STONE_BRICKS);
        field.fill(-4, 0, 5, 4, 8, 14, Blocks.AIR);
        field.fill(-4, 4, 5, 4, 4, 14, Blocks.STONE);
        field.fill(1, 4, 7, 2, 4, 11, Blocks.AIR);
        for (int i = 0; i < 5; i++) for (int x = 1; x <= 2; x++)
            field.set(field.origin.offset(x, i, 7 + i),
                    Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
        var door = field.origin.south(4);
        var state = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH)
                .setValue(DoorBlock.OPEN, escape);
        field.set(door, state);
        field.set(door.above(), state.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        AirRaidGameTests.onLoadedRange(test, field.origin.west(5), field.origin.east(5).south(15),
                field::close, () -> encounter(field, escape));
    }

    // Script the player's route only. All soldier motion, door interaction and firing use live server ticks.
    private static Vec3 route(Vec3 start, int tick) {
        double step = Math.max(0, tick / 3.0);
        if (step < 3) return start.add(0, 0, 3 + step);
        if (step < 5) return start.add(step - 3, 0, 6);
        if (step < 11) return start.add(2, Math.min(5, Math.floor((step - 5) * 2) / 2), 1 + step);
        if (step < 16) return start.add(13 - step, 5, 12);
        return start.add(-3, 5, Math.max(6, 28 - step));
    }

    private static Runnable encounter(AirRaidGameTests.TestField field, boolean escape) {
        var test = field.test;
        var player = field.player;
        var start = Vec3.atBottomCenterOf(field.origin);
        var npc = test.spawn(ModEntities.TERRORIST.get(), START);
        var gun = InfantryFireGameTests.rifle(npc).gunData();
        player.setPos(route(start, escape ? 0 : 70));
        test.assertTrue(npc.hasLineOfSight(player) == escape, "Unexpected initial visibility");
        return new Runnable() {
            int tick, contact, entered, stairs, upstairs, tracked, shot, ammo = gun.ammo.get();
            boolean blockedShot, clear = escape;
            final StringBuilder trace = new StringBuilder();

            @Override public void run() {
                tick++;
                var senses = npc.combat().senses;
                if (tracked == 0 && senses.pursued() == player) tracked = tick;
                if (contact == 0 && npc.getTarget() == player) contact = tick;
                var pos = npc.position().subtract(start);
                if (tick % 30 == 0) {
                    var path = npc.getNavigation().getPath();
                    trace.append(" ").append(tick).append("@").append(npc.blockPosition().subtract(field.origin).toShortString());
                    if (path != null) trace.append(" to ").append(path.getTarget().subtract(field.origin).toShortString())
                            .append(" #").append(path.getNextNodeIndex()).append("/").append(path.getNodeCount());
                }
                if (pos.z > 4.5 && pos.y < .1 && Math.abs(pos.x) < .6 && entered == 0) entered = tick;
                if (entered > 0 && pos.z >= 7 && pos.z < 12 && pos.y > 1 && pos.y < 5 && stairs == 0) stairs = tick;
                if (stairs > 0 && pos.y == 5 && npc.onGround() && upstairs == 0) upstairs = tick;
                if (gun.ammo.get() < ammo) {
                    if (!clear) blockedShot = true;
                    if (upstairs > 0 && npc.getTarget() == player) shot = tick;
                }
                ammo = gun.ammo.get();
                if (escape && contact > 0) player.setPos(route(start, tick - contact));
                player.setDeltaMovement(Vec3.ZERO);
                clear = CombatSenses.clear(npc, npc.getEyePosition(), CombatSenses.aimPoint(player));
                if (shot == 0 && tick < 390) return;
                String result = "UPSTAIRS escape=" + escape + " tracked=" + tracked + " contact=" + contact
                        + " entered=" + entered + " stairs=" + stairs + " upstairs=" + upstairs
                        + " shot=" + shot + " blockedShot=" + blockedShot + " pos=" + pos;
                System.out.println(result);
                if (shot == 0) System.out.println("UPSTAIRS trace " + trace
                        + " door=" + test.getLevel().getBlockState(field.origin.south(4))
                        + " player=" + player.position().subtract(start));
                npc.discard();
                field.close();
                test.assertTrue(tracked > 0 && tracked < entered && entered < stairs && stairs < upstairs
                        && shot >= upstairs && !blockedShot && contact > 0
                        && (escape ? contact < entered : contact > stairs), result);
                test.succeed();
            }
        };
    }
}
