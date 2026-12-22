package com.redabysslucia.dragonrise_reforge.powertrain;

import com.mojang.authlib.GameProfile;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModBlocks;
import com.redabysslucia.dragonrise_reforge.init.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.redabysslucia.dragonrise_reforge.powertrain.DrivingState.Mode.*;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class AceDriverGameTests {
    @GameTest(template = "dr_sbw_floor", batch = "ace_driver", timeoutTicks = 130)
    public static void aceDriver(GameTestHelper test) {
        var level = test.getLevel();
        var server = level.getServer();
        // Forge 不给 FakePlayer 颁发进度。只推进药水计时，避免自然回血和重力干扰边界。
        var player = new ServerPlayer(server, level, new GameProfile(UUID.randomUUID(), "AceDriverTest")) {
            @Override public void tick() { tickEffects(); }
        };
        new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player);
        var item = ModItems.ACE_DRIVER_TROPHY.get();
        var advancement = server.getAdvancements().getAdvancement(new ResourceLocation(Dragonrise_reforge.MODID, "ace_driver"));
        if (advancement == null || !advancement.getDisplay().getIcon().is(item)) test.fail("Missing trophy icon");
        var first = new DriverMileage();
        for (int x = 0; x <= 500; x++) first.tick(player, MANUAL, new Vec3(x, 0, 0), x);
        first.tick(player, AUTO, new Vec3(501, 0, 0), 501);
        first.tick(player, MANUAL, new Vec3(502, 0, 0), 502);
        first.tick(player, MANUAL, new Vec3(2500, 0, 0), 503);
        var second = new DriverMileage();
        for (int z = 500; z >= 0; z--) second.tick(player, HARDCORE, new Vec3(0, 0, z), 1100 - z);
        if (player.getAdvancements().getOrStartProgress(advancement).isDone() || player.getInventory().countItem(item) != 0)
            test.fail("Awarded at or before 1000 blocks");
        second.tick(player, HARDCORE, new Vec3(0.25, 0, 0), 1101);
        if (!player.getAdvancements().getOrStartProgress(advancement).isDone() || player.getInventory().countItem(item) != 1)
            test.fail("Missing advancement or trophy above 1000 blocks");
        var third = new DriverMileage();
        third.tick(player, MANUAL, Vec3.ZERO, 1200);
        third.tick(player, MANUAL, new Vec3(1, 0, 0), 1201);
        if (player.getInventory().countItem(item) != 1) test.fail("Duplicate trophy");

        var pos = test.absolutePos(new BlockPos(2, 2, 10));
        var state = ModBlocks.ACE_DRIVER_TROPHY.get().defaultBlockState();
        var drops = Block.getDrops(state, level, pos, null);
        if (drops.size() != 1 || !drops.get(0).is(item) || drops.get(0).getCount() != 1) test.fail("Incorrect drops");
        player.setPos(pos.getCenter().add(16, 0, 0));
        player.setHealth(10);
        level.addNewPlayer(player);
        level.setBlockAndUpdate(pos, state);
        test.runAfterDelay(5, () -> {
            if (!player.hasEffect(MobEffects.REGENERATION) || player.getHealth() != 11) test.fail("No healing at radius 16");
        });
        test.runAfterDelay(55, () -> {
            if (player.getHealth() != 12) test.fail("Incorrect regeneration rate");
            player.setPos(pos.getCenter().add(16.01, 0, 0));
        });
        test.runAfterDelay(105, () -> {
            boolean outside = !player.hasEffect(MobEffects.REGENERATION) && player.getHealth() == 12;
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            if (!outside) test.fail("Healing beyond radius 16");
            test.succeed();
        });
    }
}
