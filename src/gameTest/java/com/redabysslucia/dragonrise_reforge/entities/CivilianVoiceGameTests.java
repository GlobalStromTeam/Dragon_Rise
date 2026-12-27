package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.init.ModDamageTypes;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import com.redabysslucia.dragonrise_reforge.init.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class CivilianVoiceGameTests {
    private record Listener(String key, AtomicInteger calls) {}
    private static final Map<CivilianEntity, Listener> LISTENERS = new WeakHashMap<>();

    static AtomicInteger listen(CivilianEntity mob, String action) {
        String voice = (mob.female() ? "female_" : "male_") + mob.voiceVariant();
        var listener = new Listener("civilian." + voice + "." + action, new AtomicInteger());
        LISTENERS.put(mob, listener);
        return listener.calls;
    }

    static void stopListening(CivilianEntity mob) { LISTENERS.remove(mob); }

    @SubscribeEvent
    public static void hear(PlayLevelSoundEvent.AtEntity event) {
        if (!(event.getEntity() instanceof CivilianEntity npc)) return;
        var listener = LISTENERS.get(npc);
        if (listener == null || event.getSound() == null) return;
        var key = event.getSound().value().getLocation();
        System.out.println("CIVILIAN VOICE " + npc.level().getGameTime() + " " + key.getPath()
                + " " + npc.getX() + " " + npc.getZ() + " " + event.getNewVolume());
        if (event.getSource() != SoundSource.NEUTRAL || event.getNewVolume() <= 0 || event.getNewVolume() > 1
                || !key.getNamespace().equals(Dragonrise_reforge.MODID) || !key.getPath().equals(listener.key)) {
            listener.calls.set(-100);
        } else listener.calls.incrementAndGet();
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_eggs")
    public static void civilianEggs(GameTestHelper test) {
        var level = test.getLevel();
        var player = test.makeMockPlayer();
        var pos = test.absolutePos(new BlockPos(11, 3, 11));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
        for (boolean female : new boolean[]{false, true}) {
            var egg = (female ? ModItems.CIVILIAN_FEMALE_SPAWN_EGG : ModItems.CIVILIAN_MALE_SPAWN_EGG).get();
            var stack = egg.getDefaultInstance();
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            var result = egg.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            var spawned = level.getEntitiesOfClass(CivilianEntity.class, new AABB(pos).inflate(1));
            test.assertTrue(spawned.size() == 1 && stack.isEmpty() && spawned.get(0).female() == female
                    && spawned.get(0).getPickResult().is(egg), "Egg " + egg + ": " + result + " count="
                    + spawned.size() + " stack=" + stack + " hand=" + player.getMainHandItem());
            spawned.get(0).discard();
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_identity")
    public static void civilianIdentity(GameTestHelper test) {
        for (boolean female : new boolean[]{false, true}) {
            var type = (female ? ModEntities.CIVILIAN_FEMALE : ModEntities.CIVILIAN_MALE).get();
            var egg = (female ? ModItems.CIVILIAN_FEMALE_SPAWN_EGG : ModItems.CIVILIAN_MALE_SPAWN_EGG).get();
            test.assertTrue(type.getCategory() == MobCategory.CREATURE && ((SpawnEggItem) egg).getType(null) == type,
                    "Wrong category or egg");
            for (int voice = 1; voice <= 2; voice++) {
                var first = test.spawn(type, 11, 2, 11);
                var tag = first.saveWithoutId(new CompoundTag());
                tag.putInt("VoiceVariant", voice);
                tag.putInt("SkinVariant", 2 + voice);
                first.load(tag);
                tag = first.saveWithoutId(new CompoundTag());
                first.discard();
                var mob = type.create(test.getLevel());
                mob.load(tag);
                test.assertTrue(mob.female() == female && mob.voiceVariant() == voice && mob.skin().equals(first.skin())
                        && mob.getPickResult().is(egg) && mob.getTarget() == null && mob.getMainHandItem().isEmpty()
                        && !ArmedNpc.class.isInstance(mob) && !TerroristEntity.class.isInstance(mob), "Identity or faction changed");
                test.getLevel().addFreshEntity(mob);
                var heard = listen(mob, "hurt");
                mob.hurt(test.getLevel().damageSources().generic(), 2);
                mob.invulnerableTime = 0;
                mob.hurt(test.getLevel().damageSources().generic(), 1);
                test.assertTrue(heard.get() == 1, "Missing hurt or personal cooldown failed");
                stopListening(mob);
                mob.discard();
            }
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_witness")
    public static void civilianWitness(GameTestHelper test) {
        var level = test.getLevel();
        var player = test.makeMockPlayer();
        var hit = ModDamageTypes.causeGunFireHeadshotDamage(level.registryAccess(), player, player);
        var wall = new BlockPos(10, 3, 10);
        test.setBlock(wall, Blocks.STONE);
        var observer = test.spawn(ModEntities.CIVILIAN_MALE.get(), 8, 2, 10);
        var count = listen(observer, "scream");
        var hidden = test.spawn(ModEntities.TERRORIST.get(), 12, 2, 10);
        hidden.hurt(hit, 120);
        test.assertTrue(count.get() == 0 && observer.lastVoiceTime() == Long.MIN_VALUE, "Saw through a wall");
        test.setBlock(wall, Blocks.AIR);
        hidden.discard();
        var guard = test.spawn(ModEntities.PEACEKEEPERS.get(PeacekeeperEntity.Uniform.CHINA).get(), 12, 2, 10);
        guard.hurt(hit, 120);
        guard.die(hit);
        test.assertTrue(guard.headShattered() && count.get() == 1, "Headshot witness count");
        guard.discard();
        stopListening(observer);
        observer.discard();

        var seen = new HashSet<TerroristEntity.DeathEffect>();
        for (int i = 0; i <= 32 && seen.size() < 3; i++) {
            var other = test.spawn(ModEntities.CIVILIAN_FEMALE.get(), 9, 2, 10);
            var heard = listen(other, "scream");
            var victim = test.spawn(ModEntities.TERRORIST.get(), 11, 2, 10);
            victim.getRandom().setSeed(0x9e3779b97f4a7c15L * (i + 1));
            victim.setHealth(1);
            victim.hurt(level.damageSources().generic(), i == 0 ? 500 : 10);
            var effect = victim.deathEffect();
            seen.add(effect);
            test.assertTrue(heard.get() == (effect == TerroristEntity.DeathEffect.FALL ? 0 : 1),
                    "Wrong voice for " + effect + ", count " + heard);
            stopListening(other);
            other.discard();
            victim.discard();
        }
        test.assertTrue(seen.contains(TerroristEntity.DeathEffect.SINGLE) && seen.contains(TerroristEntity.DeathEffect.FALL)
                && seen.contains(TerroristEntity.DeathEffect.SHATTER), "Missing a death mode " + seen);
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_burst")
    public static void civilianBurst(GameTestHelper test) {
        var mobs = new ArrayList<CivilianEntity>();
        var counts = new ArrayList<AtomicInteger>();
        for (int i = 0; i < 16; i++) {
            var mob = test.spawn(ModEntities.CIVILIAN_FEMALE.get(), 8 + i % 4, 6, 8 + i / 4);
            mob.setNoAi(true);
            mob.setNoGravity(true);
            mobs.add(mob);
            counts.add(listen(mob, "scream"));
        }
        for (int i = 0; i < 3; i++) {
            var victim = test.spawn(ModEntities.CIVILIAN_MALE.get(), 12, 6, 10);
            victim.hurt(test.getLevel().damageSources().generic(), 500);
            victim.discard();
        }
        test.runAfterDelay(18, () -> {
            for (var npc : mobs) {
                stopListening(npc);
                npc.discard();
            }
            test.assertTrue(counts.stream().allMatch(n -> n.get() == 0 || n.get() == 1)
                    && counts.stream().filter(n -> n.get() == 1).count() == 6, "Unexpected witness burst: " + counts);
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_crowd")
    public static void civilianCrowd(GameTestHelper test) {
        var level = test.getLevel();
        var player = test.makeMockPlayer();
        var start = test.absolutePos(new BlockPos(11, 6, 11));
        player.setPos(Vec3.atBottomCenterOf(start.south(3)));
        var mobs = new ArrayList<CivilianEntity>();
        var counts = new ArrayList<AtomicInteger>();
        String[] events = {"help", "hurt", "scream", "scream", "startle", "startle"};
        for (int i = 0; i < events.length; i++) {
            var mob = test.spawn((i % 2 == 0 ? ModEntities.CIVILIAN_MALE : ModEntities.CIVILIAN_FEMALE).get(),
                    6 + 2 * i, 6, i < 4 ? 11 : 8);
            var tag = mob.saveWithoutId(new CompoundTag());
            tag.putInt("VoiceVariant", (i / 2) % 2 + 1);
            mob.load(tag);
            mob.setNoAi(true);
            mob.setNoGravity(true);
            mob.getRandom().setSeed(379 + 37L * i);
            mobs.add(mob);
            counts.add(listen(mob, events[i]));
        }
        long now = level.getGameTime();
        System.out.println("CIVILIAN CROWD START " + now + " " + start.getX() + " " + start.getZ());
        mobs.get(0).askForHelp(player);
        mobs.get(1).hurt(level.damageSources().generic(), 1);
        // Two people see the casualty before others turn the corner.
        var victim = test.spawn(ModEntities.TERRORIST.get(), 11, 6, 13);
        for (int x : new int[]{8, 9}) test.setBlock(new BlockPos(x, 7, 12), Blocks.STONE);
        for (int x = 8; x < 18; x++) test.setBlock(new BlockPos(x, 7, 9), Blocks.STONE);
        victim.hurt(level.damageSources().generic(), 500);
        victim.discard();
        var shot = com.atsuishio.superbwarfare.init.ModEntities.PROJECTILE.get().create(level);
        shot.setCustomGravity(0);
        shot.setNoHitTicks(0);
        shot.setPos(Vec3.atBottomCenterOf(start).add(-7, .9, -4.15));
        shot.setDeltaMovement(15, 0, 0);
        level.addFreshEntity(shot);
        level.tickNonPassenger(shot);
        shot.discard();
        test.runAfterDelay(18, () -> {
            var times = new HashSet<Long>();
            for (var mob : mobs) {
                times.add(mob.lastVoiceTime());
                stopListening(mob);
            }
            System.out.println("CIVILIAN CROWD END " + times + " " + counts);
            test.assertTrue(counts.stream().allMatch(n -> n.get() == 1) && times.size() > 1
                    && times.stream().allMatch(t -> t >= now && t <= now + 13), "Crowd overlap or voice identity failed " + counts);
        });
        test.runAfterDelay(50, () -> {
            counts.clear();
            for (int i = 0; i < mobs.size(); i++) {
                var npc = mobs.get(i);
                counts.add(listen(npc, i == 0 ? "hurt" : "help"));
                if (i == 0) {
                    npc.askForHelp(player);
                    test.assertTrue(npc.lastVoiceTime() < now + 20, "Help cooldown lost");
                    npc.hurt(level.damageSources().generic(), 1);
                } else {
                    npc.askForHelp(player);
                    npc.askForHelp(player);
                }
            }
        });
        test.runAfterDelay(70, () -> {
            for (var npc : mobs) {
                stopListening(npc);
                npc.discard();
            }
            System.out.println("CIVILIAN CROWD FOLLOWUP " + counts);
            test.assertTrue(counts.stream().allMatch(n -> n.get() == 1), "Later calls were repeated or lost " + counts);
            test.succeed();
        });
    }
}
