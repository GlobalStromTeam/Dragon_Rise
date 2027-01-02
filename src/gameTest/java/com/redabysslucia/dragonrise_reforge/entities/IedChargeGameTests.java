package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.init.ModSounds;
import com.mojang.authlib.GameProfile;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import com.redabysslucia.dragonrise_reforge.init.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class IedChargeGameTests {
    private static final Map<TerroristEntity, Probe> LISTENERS = new WeakHashMap<>();

    private static class Probe {
        Vec3 blast;
        final ArrayList<String> failures = new ArrayList<>();
        int beeps, blasts, afterDeath;
        boolean pursued;

        Probe(TerroristEntity mob) {
            LISTENERS.put(mob, this);
        }

        // Finish the scenario and release the fake driver before reporting failures.
        // Otherwise a crewed vehicle remains a valid target in the next test batch.
        void check(boolean ok, String message) {
            if (!ok) failures.add(message);
        }

        void finish(GameTestHelper test, ServerPlayer player, TerroristEntity mob) {
            LISTENERS.remove(mob);
            test.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            test.assertTrue(failures.isEmpty(), String.join(" | ", failures));
            test.succeed();
        }
    }

    @SubscribeEvent
    public static void listen(PlayLevelSoundEvent.AtPosition event) {
        if (event.getSound() == null) return;
        LISTENERS.forEach((mob, counts) -> {
            if (event.getLevel() != mob.level() || mob.distanceToSqr(event.getPosition()) > 2) return;
            if (event.getSound().value() == ModSounds.C4_BEEP.get() && event.getSource() == SoundSource.HOSTILE) {
                counts.beeps++;
                if (!mob.isAlive()) counts.afterDeath++;
            }
            if (event.getSound().value() == SoundEvents.GENERIC_EXPLODE && event.getNewVolume() == 4
                    && event.getSource() == SoundSource.BLOCKS) {
                counts.blasts++;
                counts.blast = event.getPosition();
            }
        });
    }

    private static ServerPlayer player(GameTestHelper test, Vec3 pos) {
        var level = test.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Charge" + level.players().size()));
        new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        player.setHealth(1000);
        player.setPos(pos);
        level.addNewPlayer(player);
        // Expire the temporary join protection before checking actual damage.
        for (int i = 0; i < 60; i++) player.tick();
        return player;
    }

    @GameTest(template = "dr_sbw_floor", batch = "ied_approach", timeoutTicks = 160)
    public static void chaseDriver(GameTestHelper test) {
        var car = test.spawn(ModEntities.HUMVEE.get(), 17, 2, 11);
        var mob = test.spawn(ModEntities.TERRORIST_BOMBER.get(), 3, 2, 11);
        var parked = car.position();
        var probe = new Probe(mob);
        var player = player(test, car.position().add(0, 0, 5));
        float health = car.getHealth();
        test.runAfterDelay(8, () -> {
            probe.check(probe.beeps >= 2 && mob.getTarget() == player && mob.getMainHandItem().isEmpty(),
                    "Spawn state beeps=" + probe.beeps + " target=" + mob.getTarget() + " item=" + mob.getMainHandItem());
            probe.check(car.boardSeat(player, 0) && car.getActiveDriver() == player, "Driver seat unavailable");
        });
        test.runAfterDelay(16, () -> probe.check(mob.getTarget() == player && mob.isSprinting()
                && mob.distanceToSqr(car) < 14 * 14, "No approach " + mob.position() + " car=" + car.position()));
        test.runAfterDelay(125, () -> {
            probe.check(mob.deathEffect() == TerroristEntity.DeathEffect.SHATTER && !mob.isAlive(),
                    "Did not shatter near hull " + mob.position() + " car=" + car.position());
            probe.check(probe.blast != null && probe.blast.distanceToSqr(parked) < 4.5 * 4.5,
                    "Premature blast at " + probe.blast + " car=" + parked);
            probe.check(car.isRemoved() || car.isWreck() || car.getHealth() < health, "No vehicle damage");
            probe.check(probe.blasts == 1 && probe.afterDeath == 0 && probe.beeps >= 4,
                    "Unexpected sounds " + probe.blasts + "/" + probe.beeps + "/" + probe.afterDeath);
            probe.check(test.getLevel().getEntitiesOfClass(IedEntity.class, mob.getBoundingBox().inflate(8)).isEmpty(),
                    "Live charge left behind");
            probe.finish(test, player, mob);
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "ied_abort", timeoutTicks = 120)
    public static void dismountAndIntercept(GameTestHelper test) {
        var car = test.spawn(ModEntities.HUMVEE.get(), 17, 2, 11);
        var mob = test.spawn(ModEntities.TERRORIST_BOMBER.get(), 3, 2, 11);
        var player = player(test, car.position().add(0, 0, 5));
        var probe = new Probe(mob);
        probe.check(((SpawnEggItem) ModItems.TERRORIST_BOMBER_SPAWN_EGG.get()).getType(null) == mob.getType(),
                "Wrong spawn egg");
        test.runAfterDelay(5, () -> probe.check(car.boardSeat(player, 1), "Passenger seat unavailable"));
        test.runAfterDelay(25, () -> {
            probe.check(mob.getTarget() == null && !mob.canAttack(player), "Targeted passenger");
            player.stopRiding();
            probe.check(car.boardSeat(player, 0), "Cannot change seats");
        });
        test.runAfterDelay(38, () -> {
            probe.check(mob.getTarget() == player, "Did not acquire driver");
            player.stopRiding();
            player.setPos(car.position().add(0, 0, 8));
        });
        test.runAfterDelay(45, () -> {
            probe.check(mob.getTarget() == player && mob.isSprinting(), "Lost driver after dismount");
            player.setGameMode(GameType.CREATIVE);
            mob.setPos(car.position().add(1, 0, 0));
        });
        test.runAfterDelay(59, () -> {
            probe.check(mob.isAlive() && mob.getTarget() == null && !mob.isSprinting(),
                    "Targeted empty car or creative player");
            mob.setHealth(1);
            mob.hurt(test.getLevel().damageSources().generic(), 2);
            probe.check(mob.deathEffect() == TerroristEntity.DeathEffect.SHATTER, "Missing intercept effect");
        });
        test.runAfterDelay(93, () -> {
            probe.check(probe.blasts == 0 && probe.afterDeath == 0, "Post-intercept blast or warning");
            probe.finish(test, player, mob);
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "ied_foot", timeoutTicks = 150)
    public static void chaseOnFoot(GameTestHelper test) {
        var mob = test.spawn(ModEntities.TERRORIST_BOMBER.get(), 3, 2, 5);
        var probe = new Probe(mob);
        var player = player(test, mob.position().add(14, 0, 0));
        var destination = player.position().add(0, 0, 11);
        float health = player.getHealth();
        test.runAfterDelay(12, () -> {
            probe.check(mob.getTarget() == player && mob.isSprinting() && mob.distanceToSqr(player) < 14 * 14,
                    "No approach on foot");
            player.setPos(destination);
        });
        test.runAfterDelay(115, () -> {
            probe.check(probe.blast != null && probe.blast.distanceToSqr(destination.add(0, 0.9, 0)) <= 1.81 * 1.81,
                    "Did not follow moving player to contact " + probe.blast + " expected " + destination);
            probe.check(player.getHealth() < health, "Player took no damage");
            probe.check(!mob.isAlive() && mob.deathEffect() == TerroristEntity.DeathEffect.SHATTER
                    && probe.blasts == 1 && probe.beeps >= 2 && probe.afterDeath == 0, "Incorrect foot detonation");
            probe.finish(test, player, mob);
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "ied_priority", timeoutTicks = 130)
    public static void preferDriverThenResumeFootChase(GameTestHelper test) {
        var car = test.spawn(ModEntities.HUMVEE.get(), 18, 2, 4);
        var mob = test.spawn(ModEntities.TERRORIST_BOMBER.get(), 3, 2, 4);
        var probe = new Probe(mob);
        var walker = player(test, mob.position().add(0, 0, 14));
        var driver = player(test, car.position().add(0, 0, 5));
        probe.check(car.boardSeat(driver, 1), "Cannot board passenger");
        test.runAfterDelay(10, () -> {
            probe.check(mob.getTarget() == walker && mob.isSprinting(), "Passenger blocked foot chase");
            driver.stopRiding();
            probe.check(car.boardSeat(driver, 0), "Cannot take driver seat");
        });
        test.runAfterDelay(20, () -> {
            probe.check(mob.getTarget() == driver && mob.distanceToSqr(walker) < mob.distanceToSqr(car),
                    "Closer walker superseded occupied vehicle");
            driver.stopRiding();
            driver.setGameMode(GameType.SPECTATOR);
        });
        test.runAfterDelay(25, () -> probe.check(mob.getTarget() == walker,
                "Did not resume foot chase after driver left"));
        test.runAfterDelay(105, () -> {
            probe.check(probe.blasts == 1 && walker.getHealth() < walker.getMaxHealth(), "No foot fallback blast");
            test.getLevel().removePlayerImmediately(driver, Entity.RemovalReason.DISCARDED);
            probe.finish(test, walker, mob);
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "ied_cover", timeoutTicks = 150)
    public static void wallAndTank(GameTestHelper test) {
        var tank = test.spawn(ModEntities.T55A.get(), 16, 2, 11);
        var mob = test.spawn(ModEntities.TERRORIST_BOMBER.get(), 4, 2, 11);
        var parked = tank.position();
        // Keep the unprotected test player outside the hull while the physics body settles.
        var player = player(test, parked.add(0, 0, 5));
        for (int z = 1; z <= 20; z++) for (int y = 2; y <= 5; y++)
            test.setBlock(new BlockPos(10, y, z), Blocks.STONE);
        var probe = new Probe(mob);
        test.runAfterDelay(12, () -> {
            probe.check(player.isAlive() && tank.boardSeat(player, 0) && tank.getActiveDriver() == player, "Cannot drive tank");
        });
        test.runAfterDelay(30, () -> {
            probe.check(mob.getTarget() == null && mob.isAlive(), "Saw tank through wall");
            for (int z = 8; z <= 14; z++) for (int y = 2; y <= 5; y++)
                test.setBlock(new BlockPos(10, y, z), Blocks.AIR);
        });
        test.onEachTick(() -> {
            if (mob.getTarget() == player && mob.isSprinting()) probe.pursued = true;
        });
        test.runAfterDelay(118, () -> {
            probe.check(probe.blast != null && probe.blast.distanceToSqr(parked) < 4.5 * 4.5,
                    "Premature blast at " + probe.blast + " tank=" + parked);
            probe.check(probe.pursued && probe.blasts == 1,
                    "Tank pursuit chased=" + probe.pursued + " blasts=" + probe.blasts);
            probe.check(mob.deathEffect() == TerroristEntity.DeathEffect.SHATTER && !mob.isAlive(),
                    "Failed to reach tracked hull " + mob.position() + " tank=" + tank.position());
            probe.finish(test, player, mob);
        });
    }
}
