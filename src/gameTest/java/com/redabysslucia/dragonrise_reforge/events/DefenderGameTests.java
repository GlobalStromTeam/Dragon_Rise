package com.redabysslucia.dragonrise_reforge.events;

import com.atsuishio.superbwarfare.init.ModDamageTypes;
import com.mojang.authlib.GameProfile;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.PeacekeeperEntity;
import com.redabysslucia.dragonrise_reforge.entities.TerroristEntity.DeathEffect;
import com.redabysslucia.dragonrise_reforge.init.ModBlocks;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import com.redabysslucia.dragonrise_reforge.init.ModItems;
import com.redabysslucia.dragonrise_reforge.init.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class DefenderGameTests {
    private static final class TestPlayer extends ServerPlayer {
        int unlockSounds;

        TestPlayer(GameTestHelper test) {
            super(test.getLevel().getServer(), test.getLevel(), new GameProfile(UUID.randomUUID(), "DefenderTest"));
        }

        @Override public void tick() { tickEffects(); }

        @Override
        public void playNotifySound(SoundEvent sound, SoundSource source, float volume, float pitch) {
            if (sound == ModSounds.PTSD_UNLOCK.get()) unlockSounds++;
            super.playNotifySound(sound, source, volume, pitch);
        }
    }

    private static TestPlayer player(GameTestHelper test) {
        var player = new TestPlayer(test);
        new ServerGamePacketListenerImpl(test.getLevel().getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        player.setPos(test.absolutePos(new BlockPos(3, 2, 3)).getCenter());
        return player;
    }

    @GameTest(template = "dr_sbw_floor", batch = "ptsd")
    public static void shatterWitnesses(GameTestHelper test) {
        var level = test.getLevel();
        var manager = level.getServer().getAdvancements();
        var root = manager.getAdvancement(new ResourceLocation(Dragonrise_reforge.MODID, "war_and_peace"));
        var ptsd = manager.getAdvancement(new ResourceLocation(Dragonrise_reforge.MODID, "ptsd_level_1"));
        if (ptsd == null || root == null || ptsd.getParent() != root || !ptsd.getDisplay().isHidden()
                || !ptsd.getDisplay().shouldShowToast() || ptsd.getDisplay().shouldAnnounceChat()
                || !ptsd.getDisplay().getIcon().is(ModItems.PTSD_ICON.get()))
            test.fail("Missing hidden War and Peace advancement or PTSD icon");

        var witness = player(test);
        var bystander = player(test);
        level.addNewPlayer(witness);
        level.addNewPlayer(bystander);
        try {
            var progress = witness.getAdvancements().getOrStartProgress(ptsd);
            var otherProgress = bystander.getAdvancements().getOrStartProgress(ptsd);
            var normal = test.spawn(ModEntities.TERRORIST.get(), 3, 2, 6);
            var origin = normal.position();
            normal.setHealth(1);
            normal.hurt(level.damageSources().generic(), 3);
            if (normal.isAlive() || progress.isDone() || otherProgress.isDone())
                test.fail("Ordinary deaths must not unlock PTSD");

            witness.setYRot(-90); // Facing +X, away from the effect.
            witness.setPos(origin.add(16.01, 0, 0));
            bystander.setGameMode(GameType.SPECTATOR);
            var distant = test.spawn(ModEntities.TERRORIST.get(), 3, 2, 6);
            distant.hurt(level.damageSources().generic(), 100);
            if (distant.deathEffect() != DeathEffect.SHATTER || progress.isDone() || otherProgress.isDone())
                test.fail("A spectator or a player facing away beyond 16 blocks unlocked PTSD");
            if (witness.unlockSounds != 0 || bystander.unlockSounds != 0)
                test.fail("Unlock sound played before completion");

            witness.setPos(origin.add(16, 0, 0));
            bystander.setGameMode(GameType.SURVIVAL);
            var nearby = test.spawn(ModEntities.TERRORIST_DRIVER.get(), 3, 2, 6);
            nearby.hurt(level.damageSources().generic(), 100);
            if (nearby.deathEffect() != DeathEffect.SHATTER || !progress.isDone() || !otherProgress.isDone())
                test.fail("All nearby witnesses, including one exactly 16 blocks away, should unlock PTSD");
            if (witness.unlockSounds != 1 || bystander.unlockSounds != 1)
                test.fail("Each new witness should hear the unlock sound once");
            test.spawn(ModEntities.TERRORIST.get(), 3, 2, 6).hurt(level.damageSources().generic(), 100);
            if (witness.unlockSounds != 1 || bystander.unlockSounds != 1)
                test.fail("Repeated shattering replayed the unlock sound");
            witness.getAdvancements().revoke(ptsd, "witness");
            witness.getAdvancements().award(ptsd, "witness");
            if (witness.unlockSounds != 2 || bystander.unlockSounds != 1)
                test.fail("Re-granting the advancement must play audio only for the recipient");
        } finally {
            level.removePlayerImmediately(witness, Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(bystander, Entity.RemovalReason.DISCARDED);
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "ptsd")
    public static void forwardWitnesses(GameTestHelper test) {
        var level = test.getLevel();
        var ptsd = level.getServer().getAdvancements().getAdvancement(
                new ResourceLocation(Dragonrise_reforge.MODID, "ptsd_level_1"));
        var witness = player(test);
        var other = player(test);
        var shooter = test.spawn(EntityType.ZOMBIE, 5, 2, 6);
        var headshot = ModDamageTypes.causeGunFireHeadshotAbsoluteDamage(level.registryAccess(), shooter, shooter);
        var target = test.spawn(ModEntities.TERRORIST.get(), 3, 2, 6);
        var origin = target.position();
        witness.setYRot(0); // Facing +Z.
        other.setYRot(0);
        witness.setPos(origin.add(0, 0, -32.01));
        other.setPos(origin.add(20, 0, -10));
        level.addNewPlayer(witness);
        level.addNewPlayer(other);
        try {
            var progress = witness.getAdvancements().getOrStartProgress(ptsd);
            var otherProgress = other.getAdvancements().getOrStartProgress(ptsd);
            target.hurt(headshot, 100);
            if (!target.headShattered() || progress.isDone() || otherProgress.isDone())
                test.fail("Headshot beyond 32 blocks or outside the forward cone unlocked PTSD");

            witness.setPos(origin.add(0, 0, -32));
            other.setPos(origin.add(0, 0, 16));
            var nearby = test.spawn(ModEntities.TERRORIST.get(), 3, 2, 6);
            nearby.hurt(headshot, 100);
            if (!nearby.headShattered() || !progress.isDone() || !otherProgress.isDone())
                test.fail("Headshot exactly 32 blocks ahead or 16 blocks behind should unlock PTSD");

            witness.getAdvancements().revoke(ptsd, "witness");
            witness.setPos(origin.add(10, 0, -20));
            var ally = test.spawn(ModEntities.PEACEKEEPERS.get(PeacekeeperEntity.Uniform.CHINA).get(), 3, 2, 6);
            ally.hurt(level.damageSources().generic(), 100);
            if (ally.deathEffect() != DeathEffect.SHATTER || !progress.isDone())
                test.fail("A peacekeeper shattering diagonally ahead should unlock PTSD");
            if (witness.unlockSounds != 2 || other.unlockSounds != 1)
                test.fail("Witness sounds must match the number of unlocks");
        } finally {
            level.removePlayerImmediately(witness, Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(other, Entity.RemovalReason.DISCARDED);
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "defender")
    public static void defenderKills(GameTestHelper test) {
        var level = test.getLevel();
        var player = player(test);
        var trophies = ModItems.DEFENDER_TROPHY.get();
        var manager = level.getServer().getAdvancements();
        var root = manager.getAdvancement(new ResourceLocation(Dragonrise_reforge.MODID, "war_and_peace"));
        var defender = manager.getAdvancement(new ResourceLocation(Dragonrise_reforge.MODID, "defender"));
        var driver = manager.getAdvancement(new ResourceLocation(Dragonrise_reforge.MODID, "ace_driver"));
        if (root == null || root.getParent() != null || defender == null || driver == null
                || driver.getParent() != root || defender.getParent() != root || !defender.getDisplay().getIcon().is(trophies))
            test.fail("Missing War and Peace tab, challenge or trophy icon");

        var melee = level.damageSources().playerAttack(player);
        test.spawn(EntityType.HUSK, 4, 2, 3).hurt(melee, 100);
        test.spawn(ModEntities.TERRORIST.get(), 4, 2, 3).hurt(level.damageSources().generic(), 100);
        var types = ModEntities.TERRORISTS;
        for (int i = 0; i < 10; i++) {
            test.spawn(types.get(i % types.size()).get(), 5 + i, 2, 4).hurt(melee, 100);
        }
        if (player.getAdvancements().getOrStartProgress(defender).isDone() || player.getInventory().countItem(trophies) != 0)
            test.fail("Awarded at or before ten player kills");
        var arrow = new Arrow(level, player);
        test.spawn(ModEntities.TERRORIST_DRIVER.get(), 15, 2, 4).hurt(level.damageSources().arrow(arrow, player), 100);
        if (!player.getAdvancements().getOrStartProgress(defender).isDone() || player.getInventory().countItem(trophies) != 1)
            test.fail("Missing trophy for eleventh kill by projectile");
        test.spawn(ModEntities.TERRORIST.get(), 16, 2, 4).hurt(melee, 100);
        if (player.getInventory().countItem(trophies) != 1) test.fail("Duplicate defender trophy");

        var returning = player(test);
        returning.awardStat(Stats.ENTITY_KILLED.get(ModEntities.TERRORIST_SNIPER.get()), 11);
        DefenderAdvancement.onLogin(new PlayerEvent.PlayerLoggedInEvent(returning));
        DefenderAdvancement.onLogin(new PlayerEvent.PlayerLoggedInEvent(returning));
        if (returning.getInventory().countItem(trophies) != 1) test.fail("Incorrect reward on login");
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "defender")
    public static void betterTomorrow(GameTestHelper test) {
        var level = test.getLevel();
        var manager = level.getServer().getAdvancements();
        var defender = manager.getAdvancement(new ResourceLocation(Dragonrise_reforge.MODID, "defender"));
        var tomorrow = manager.getAdvancement(new ResourceLocation(Dragonrise_reforge.MODID, "better_tomorrow"));
        var wreath = ModItems.UN_HELMET_WREATH.get();
        var trophy = ModItems.DEFENDER_TROPHY.get();
        if (tomorrow == null || tomorrow.getParent() != defender || !tomorrow.getDisplay().getIcon().is(wreath))
            test.fail("Missing Defender follow-up or UN helmet wreath icon");

        var player = player(test);
        var types = ModEntities.TERRORISTS;
        for (int i = 0; i < 100; i++) player.awardStat(Stats.ENTITY_KILLED.get(types.get(i % types.size()).get()));
        DefenderAdvancement.onLogin(new PlayerEvent.PlayerLoggedInEvent(player));
        if (player.getInventory().countItem(trophy) != 1 || player.getInventory().countItem(wreath) != 0
                || player.getAdvancements().getOrStartProgress(tomorrow).isDone())
            test.fail("At 100 kills only Defender should be complete");

        var arrow = new Arrow(level, player);
        test.spawn(ModEntities.TERRORIST_DRIVER.get(), 6, 2, 4).hurt(level.damageSources().arrow(arrow, player), 100);
        if (!player.getAdvancements().getOrStartProgress(tomorrow).isDone() || player.getInventory().countItem(wreath) != 1)
            test.fail("Missing wreath at 101 kills after Defender");
        test.spawn(ModEntities.TERRORIST.get(), 7, 2, 4).hurt(level.damageSources().playerAttack(player), 100);
        DefenderAdvancement.onLogin(new PlayerEvent.PlayerLoggedInEvent(player));
        if (player.getInventory().countItem(wreath) != 1 || player.getInventory().countItem(trophy) != 1)
            test.fail("Duplicate reward after another kill or login");

        var returning = player(test);
        returning.awardStat(Stats.ENTITY_KILLED.get(ModEntities.TERRORIST_SNIPER.get()), 101);
        DefenderAdvancement.onLogin(new PlayerEvent.PlayerLoggedInEvent(returning));
        if (returning.getInventory().countItem(trophy) != 1 || returning.getInventory().countItem(wreath) != 1)
            test.fail("Missing retroactive reward for an existing player");

        var pos = test.absolutePos(new BlockPos(10, 2, 10));
        var state = ModBlocks.UN_HELMET_WREATH.get().defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var drops = Block.getDrops(level.getBlockState(pos), level, pos, null);
        if (drops.size() != 1 || !drops.get(0).is(wreath) || drops.get(0).getCount() != 1
                || level.getBlockTicks().hasScheduledTick(pos, state.getBlock()))
            test.fail("The decorative wreath should drop itself and schedule no aura");
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "defender", timeoutTicks = 170)
    public static void defenderAura(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(2, 2, 10));
        var state = ModBlocks.DEFENDER_TROPHY.get().defaultBlockState();
        var drops = Block.getDrops(state, level, pos, null);
        if (drops.size() != 1 || !drops.get(0).is(ModItems.DEFENDER_TROPHY.get()) || drops.get(0).getCount() != 1)
            test.fail("Defender trophy should drop itself");
        var player = player(test);
        player.setPos(pos.getCenter().add(16, 0, 0));
        level.addNewPlayer(player);
        level.setBlockAndUpdate(pos, state);
        level.setBlockAndUpdate(pos.east(), ModBlocks.ACE_DRIVER_TROPHY.get().defaultBlockState());
        var resistance = MobEffects.DAMAGE_RESISTANCE;
        test.runAfterDelay(5, () -> {
            var effect = player.getEffect(resistance);
            if (effect == null || effect.getAmplifier() != 0 || !player.hasEffect(MobEffects.REGENERATION))
                test.fail("Expected both trophy effects at radius 16");
            level.setBlockAndUpdate(pos.east(2), state);
        });
        test.runAfterDelay(60, () -> {
            var effect = player.getEffect(resistance);
            if (effect == null || effect.getAmplifier() != 0) test.fail("Incorrect renewal or stacking");
            player.addEffect(new MobEffectInstance(resistance, 100, 1));
        });
        test.runAfterDelay(110, () -> {
            var effect = player.getEffect(resistance);
            if (effect == null || effect.getAmplifier() != 1) test.fail("Stronger resistance overwritten");
            level.removeBlock(pos.east(2), false);
            player.removeEffect(resistance);
            player.setPos(pos.getCenter().add(16.01, 0, 0));
        });
        test.runAfterDelay(155, () -> {
            boolean outside = !player.hasEffect(resistance);
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            if (!outside) test.fail("Resistance granted outside radius 16");
            test.succeed();
        });
    }
}
