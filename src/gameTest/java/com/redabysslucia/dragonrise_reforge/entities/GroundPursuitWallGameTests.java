package com.redabysslucia.dragonrise_reforge.entities;

import com.mojang.authlib.GameProfile;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class GroundPursuitWallGameTests {
    private static ServerPlayer player(GameTestHelper test) {
        var level = test.getLevel();
        var p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "WallChaseTest"));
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

    @GameTest(template = "dr_sbw_floor", batch = "pursuit_ground_wall", timeoutTicks = 285)
    public static void groundWallStillApproaches(GameTestHelper test) {
        var p = player(test);
        var origin = test.absolutePos(new BlockPos(11, 8, 11));
        for (int x = -22; x <= 22; x++) for (int z = -14; z <= 61; z++)
            test.getLevel().setBlock(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
        p.setGameMode(GameType.SURVIVAL);
        for (int x = -5; x <= 10; x++) for (int y = 0; y <= 10; y++) for (int z = 5; z <= 60; z++)
            test.getLevel().setBlock(origin.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        for (int x = -4; x <= 4; x++) for (int y = 0; y <= 4; y++)
            test.getLevel().setBlock(origin.offset(x, y, 15), Blocks.STONE.defaultBlockState(), 2);
        p.setPos(Vec3.atBottomCenterOf(origin.south(55)));
        var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 8, 11);
        npc.addTag("dr_def_unit");
        test.assertTrue(BattleOrders.issue(npc, "attack", p, null, 0), "Missing initial order");
        var state = new Object() { int tick; boolean seen, other; TerroristEntity extra; };
        test.onEachTick(() -> {
            int t = ++state.tick;
            if (t == 18) {
                test.assertTrue(!CombatSenses.clear(npc, npc.getEyePosition(), p.getEyePosition())
                                && npc.getTarget() == null,
                        "Engaged through a ground-floor wall");
                state.extra = test.spawn(ModEntities.TERRORIST.get(), 12, 8, 11);
                state.extra.addTag("dr_danger_raid");
            }
            state.seen |= npc.getTarget() == p;
            state.other |= state.extra != null && state.extra.getTarget() == p;
            if (t < 230 || !(state.seen && state.other && p.getHealth() < 1000
                    && npc.distanceTo(p) < 51 && state.extra.distanceTo(p) < 51)) return;
            npc.discard();
            state.extra.discard();
            remove(p);
            test.succeed();
        });
        test.runAfterDelay(250, () -> {
            if (npc.isRemoved()) return;
            System.out.println("RAID WALL FAIL pos=" + npc.position() + " dist=" + npc.distanceTo(p)
                    + " seen=" + state.seen + " extra=" + (state.extra == null ? "null" : state.extra.position())
                    + " other=" + state.other + " health=" + p.getHealth());
            npc.discard();
            if (state.extra != null) state.extra.discard();
            remove(p);
            test.assertTrue(state.seen && state.other && p.getHealth() < 1000
                            && npc.distanceTo(p) < 51 && state.extra.distanceTo(p) < 51,
                    "Ground pursuit failed around the original wall");
        });
    }
}
