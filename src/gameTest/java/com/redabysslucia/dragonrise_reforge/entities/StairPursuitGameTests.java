package com.redabysslucia.dragonrise_reforge.entities;

import com.mojang.authlib.GameProfile;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class StairPursuitGameTests {
    private static ServerPlayer player(GameTestHelper test) {
        var level = test.getLevel();
        var p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "StairTest"));
        new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), p);
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        p.setHealth(1000);
        p.setPos(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(11, 2, 11))));
        var center = new net.minecraft.world.level.ChunkPos(p.blockPosition());
        level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.FORCED, center, 9, center);
        p.getPersistentData().putLong("TestCenter", center.toLong());
        level.addNewPlayer(p);
        for (int i = 0; i < 60; i++) p.tick();
        return p;
    }

    private static void remove(ServerPlayer p) {
        var center = new net.minecraft.world.level.ChunkPos(p.getPersistentData().getLong("TestCenter"));
        p.serverLevel().getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.FORCED, center, 9, center);
        p.stopRiding();
        p.serverLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
    }

    private static BlockPos field(GameTestHelper test, ServerPlayer p) {
        var origin = test.absolutePos(new BlockPos(11, 8, 11));
        for (int x = -22; x <= 22; x++) for (int z = -14; z <= 61; z++)
            test.getLevel().setBlock(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
        p.setGameMode(GameType.SURVIVAL);
        return origin;
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_stairs", timeoutTicks = 420)
    public static void upstairs(GameTestHelper test) {
        var p = player(test);
        var origin = field(test, p);
        for (int x = -5; x <= 10; x++) for (int y = 0; y <= 10; y++) for (int z = 5; z <= 31; z++)
            test.getLevel().setBlock(origin.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        // A closed upper room reached only by a wooden exterior staircase. The roof and
        // walls keep the player out of sight while the pursuer is still on the ground floor.
        for (int x = -3; x <= 3; x++) for (int z = 15; z <= 22; z++)
            test.getLevel().setBlock(origin.offset(x, 4, z), Blocks.OAK_PLANKS.defaultBlockState(), 2);
        for (int x = -3; x <= 3; x++) for (int z = 15; z <= 22; z++)
            test.getLevel().setBlock(origin.offset(x, 8, z), Blocks.OAK_PLANKS.defaultBlockState(), 2);
        for (int x = -3; x <= 3; x++) for (int y = 5; y <= 7; y++) {
            test.getLevel().setBlock(origin.offset(x, y, 15), Blocks.OAK_PLANKS.defaultBlockState(), 2);
            test.getLevel().setBlock(origin.offset(x, y, 22), Blocks.OAK_PLANKS.defaultBlockState(), 2);
        }
        for (int z = 15; z <= 22; z++) for (int y = 5; y <= 7; y++) {
            test.getLevel().setBlock(origin.offset(-3, y, z), Blocks.OAK_PLANKS.defaultBlockState(), 2);
            if (z < 18 || z > 20)
                test.getLevel().setBlock(origin.offset(3, y, z), Blocks.OAK_PLANKS.defaultBlockState(), 2);
        }
        for (int i = 0; i < 5; i++) for (int z = 18; z <= 20; z++)
            test.getLevel().setBlock(origin.offset(8 - i, i, z),
                    Blocks.OAK_STAIRS.defaultBlockState()
                            .setValue(StairBlock.FACING, Direction.WEST)
                            .setValue(StairBlock.HALF, Half.BOTTOM), 2);
        p.setPos(Vec3.atBottomCenterOf(origin.offset(0, 5, 18)));
        var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 8, 11);
        npc.addTag("dr_def_unit");
        test.assertTrue(BattleOrders.issue(npc, "attack", p, null, 0), "Missing initial order");
        var state = new Object() { double closest; int elevatedAt; };
        state.closest = npc.distanceToSqr(p);
        test.onEachTick(() -> {
            state.closest = Math.min(state.closest, npc.distanceToSqr(p));
            if (state.elevatedAt == 0 && npc.getY() >= origin.getY() + 4.9) state.elevatedAt = npc.tickCount;
            if (state.elevatedAt == 0 || npc.distanceToSqr(p) > 25) return;
            System.out.println("RAID STAIRS t=" + npc.tickCount + " origin=" + origin + " pos=" + npc.position()
                    + " target=" + p.position() + " dist=" + npc.distanceTo(p)
                    + " elevatedAt=" + state.elevatedAt + " path=" + npc.getNavigation().getPath());
            npc.discard();
            remove(p);
            test.succeed();
        });
        test.runAfterDelay(390, () -> {
            if (npc.isRemoved()) return;
            System.out.println("RAID STAIRS FAIL origin=" + origin + " pos=" + npc.position()
                    + " target=" + p.position() + " dist=" + npc.distanceTo(p)
                    + " closest=" + Math.sqrt(state.closest) + " elevatedAt=" + state.elevatedAt
                    + " targetNow=" + npc.getTarget() + " path=" + npc.getNavigation().getPath());
            npc.discard();
            remove(p);
            test.assertTrue(state.elevatedAt > 0 && npc.distanceToSqr(p) <= 25,
                    "Pursuer failed to climb the wooden stairs and reach the upstairs room");
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_stairs_visible", timeoutTicks = 360)
    public static void visibleUpstairs(GameTestHelper test) {
        var p = player(test);
        var origin = field(test, p);
        for (int x = -5; x <= 10; x++) for (int y = 0; y <= 10; y++) for (int z = 5; z <= 31; z++)
            test.getLevel().setBlock(origin.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        for (int x = -3; x <= 3; x++) for (int z = 15; z <= 21; z++)
            test.getLevel().setBlock(origin.offset(x, 4, z), Blocks.OAK_PLANKS.defaultBlockState(), 2);
        for (int i = 0; i < 5; i++) for (int x = -1; x <= 1; x++)
            test.getLevel().setBlock(origin.offset(x, i, 10 + i),
                    Blocks.OAK_STAIRS.defaultBlockState()
                            .setValue(StairBlock.FACING, Direction.SOUTH)
                            .setValue(StairBlock.HALF, Half.BOTTOM), 2);
        p.setPos(Vec3.atBottomCenterOf(origin.offset(0, 5, 18)));
        var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 8, 11);
        npc.addTag("dr_def_unit");
        test.assertTrue(BattleOrders.issue(npc, "attack", p, null, 0), "Missing initial order");
        var state = new Object() { double closest; int elevatedAt; };
        state.closest = npc.distanceToSqr(p);
        test.onEachTick(() -> {
            state.closest = Math.min(state.closest, npc.distanceToSqr(p));
            if (state.elevatedAt == 0 && npc.getY() >= origin.getY() + 4.9) state.elevatedAt = npc.tickCount;
            if (state.elevatedAt == 0 || npc.distanceToSqr(p) > 25) return;
            System.out.println("RAID STAIRS VISIBLE t=" + npc.tickCount + " pos=" + npc.position()
                    + " target=" + p.position() + " dist=" + npc.distanceTo(p)
                    + " elevatedAt=" + state.elevatedAt);
            npc.discard();
            remove(p);
            test.succeed();
        });
        test.runAfterDelay(330, () -> {
            if (npc.isRemoved()) return;
            System.out.println("RAID STAIRS VISIBLE FAIL pos=" + npc.position()
                    + " target=" + p.position() + " dist=" + npc.distanceTo(p)
                    + " closest=" + Math.sqrt(state.closest) + " elevatedAt=" + state.elevatedAt
                    + " targeted=" + npc.getTarget());
            npc.discard();
            remove(p);
            test.assertTrue(state.elevatedAt > 0 && npc.distanceToSqr(p) <= 25,
                    "Visible target upstairs did not pull the pursuer up the stairs");
        });
    }
}
