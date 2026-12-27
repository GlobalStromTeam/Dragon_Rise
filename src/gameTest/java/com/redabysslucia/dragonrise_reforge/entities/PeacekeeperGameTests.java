package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.atsuishio.superbwarfare.entity.ai.goal.GunShootGoal;
import com.atsuishio.superbwarfare.init.ModDamageTypes;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion;
import com.redabysslucia.dragonrise_reforge.client.particle.FractureMesh;
import com.redabysslucia.dragonrise_reforge.client.particle.PeacekeeperMesh;
import com.redabysslucia.dragonrise_reforge.entities.PeacekeeperEntity.Uniform;
import com.redabysslucia.dragonrise_reforge.entities.TerroristEntity.DeathEffect;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import com.redabysslucia.dragonrise_reforge.init.ModItems;
import com.redabysslucia.dragonrise_reforge.init.ModTabs;
import com.redabysslucia.dragonrise_reforge.item.PeacekeeperSpawnEgg;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;

import java.util.EnumSet;
import java.util.List;

@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class PeacekeeperGameTests {
    private static boolean simulateOtherTab, injected;

    @SubscribeEvent
    public static void offerLegacyEggs(BuildCreativeModeTabContentsEvent event) {
        if (!simulateOtherTab || !event.getTabKey().equals(CreativeModeTabs.SPAWN_EGGS)) return;
        injected = true;
        for (var old : ModItems.PEACEKEEPER_EGGS.values()) {
            var stack = old.get().getDefaultInstance();
            stack.getOrCreateTag().putBoolean("LegacyTest", true);
            event.accept(stack, CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY);
        }
    }

    @GameTest(template = "dr_sbw_floor", batch = "peacekeeper_creative")
    public static void creativeEggs(GameTestHelper test) {
        var level = test.getLevel();
        var unified = ModItems.PEACEKEEPER_SPAWN_EGG.get();
        var old = ModItems.PEACEKEEPER_EGGS.values().stream().map(egg -> egg.get()).toList();
        injected = false;
        simulateOtherTab = true;
        try {
            for (boolean operator : List.of(false, true)) {
                CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), operator, level.registryAccess());
                for (var tab : CreativeModeTabs.allTabs()) {
                    test.assertTrue(tab.getDisplayItems().stream().noneMatch(s -> old.contains(s.getItem()))
                            && tab.getSearchTabDisplayItems().stream().noneMatch(s -> old.contains(s.getItem())),
                            "Legacy egg in " + tab.getDisplayName().getString());
                }
                test.assertTrue(ModTabs.MISC_TAB.get().getDisplayItems().stream().filter(s -> s.is(unified)).count() == 1,
                        "Expected one egg in miscellaneous");
                test.assertTrue(CreativeModeTabs.searchTab().getDisplayItems().stream().filter(s -> s.is(unified)).count() == 1,
                        "Expected one egg in creative search");
            }
            test.assertTrue(injected && old.size() == 12, "Legacy test entries not exercised");
        } finally {
            simulateOtherTab = false;
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "peacekeeper_egg")
    public static void biomeEgg(GameTestHelper test) {
        var level = test.getLevel();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var europe = PeacekeeperSpawnEgg.pool(biomes.getHolderOrThrow(Biomes.PLAINS));
        var africa = PeacekeeperSpawnEgg.pool(biomes.getHolderOrThrow(Biomes.SAVANNA));
        var asia = PeacekeeperSpawnEgg.pool(biomes.getHolderOrThrow(Biomes.DESERT));
        var all = EnumSet.copyOf(europe);
        all.addAll(asia);
        all.addAll(africa);
        test.assertTrue(all.size() == 12 && europe.containsAll(List.of(Uniform.FRANCE, Uniform.ITALY))
                && africa.containsAll(List.of(Uniform.GHANA, Uniform.NEPAL))
                && asia.containsAll(List.of(Uniform.CHINA, Uniform.INDONESIA)), "Incorrect regional pools");
        var player = test.makeMockPlayer();
        var egg = ModItems.PEACEKEEPER_SPAWN_EGG.get().getDefaultInstance();
        player.setItemInHand(InteractionHand.MAIN_HAND, egg);
        var pos = test.absolutePos(new BlockPos(10, 2, 10));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
        egg.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        var soldiers = level.getEntitiesOfClass(PeacekeeperEntity.class, new AABB(pos).inflate(1));
        test.assertTrue(soldiers.size() == 1 && egg.isEmpty(), "Unified egg failed to spawn once");
        var soldier = soldiers.get(0);
        test.assertTrue(PeacekeeperSpawnEgg.pool(level.getBiome(pos)).contains(soldier.uniform)
                && soldier.getPickResult().is(ModItems.PEACEKEEPER_SPAWN_EGG.get()), "Wrong biome or pick result");
        soldier.discard();
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "peacekeeper_squads")
    public static void regionalSquads(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(11, 2, 10));
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPosition(pos.getCenter());
        for (String region : List.of("europe", "asia", "africa")) {
            level.getServer().getCommands().performPrefixedCommand(source, "function dragonrise_reforge:spawn/peacekeepers_" + region);
            var group = level.getEntitiesOfClass(PeacekeeperEntity.class, new AABB(pos).inflate(4));
            var expected = switch (region) {
                case "europe" -> EnumSet.of(Uniform.FRANCE, Uniform.FRANCE_UNHELMETED, Uniform.ITALY, Uniform.ITALY_UNHELMETED);
                case "asia" -> EnumSet.of(Uniform.CHINA, Uniform.CHINA_UNHELMETED, Uniform.INDONESIA, Uniform.INDONESIA_UNHELMETED);
                default -> EnumSet.of(Uniform.NEPAL, Uniform.NEPAL_UNHELMETED, Uniform.GHANA, Uniform.GHANA_UNHELMETED);
            };
            for (var soldier : group) {
                if (!expected.remove(soldier.uniform)) test.fail("Wrong squad member " + soldier.uniform);
                soldier.discard();
            }
            if (!expected.isEmpty()) test.fail("Missing squad members " + expected);
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "peacekeepers")
    public static void compactSkins(GameTestHelper test) {
        for (var style : List.of(PeacekeeperMesh.Style.BARE, PeacekeeperMesh.Style.BLUE_HELMET)) {
            for (var mode : FragmentMotion.Injury.values()) {
                var pieces = FragmentMotion.burst(Vec3.ZERO, 0, new Vector3f(), 470L, 0, 0, mode);
                for (var p : pieces) for (var section : FractureMesh.of(p, style)) {
                    if (!section.part().organ() && section.skin().isEmpty()) test.fail("Missing uniform on " + section.part());
                    for (var face : section.skin()) {
                        if (face.u() < 0 || face.v() < 0 || face.u() + face.width() > 32 || face.v() + face.height() > 32)
                            test.fail("Out-of-bounds uniform UV on " + mode);
                    }
                }
            }
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "peacekeepers")
    public static void uniformsAndLoadouts(GameTestHelper test) {
        var level = test.getLevel();
        if (ModEntities.PEACEKEEPERS.size() != 12 || ModItems.PEACEKEEPER_EGGS.size() != 12)
            test.fail("Expected six helmet and six unhelmeted uniforms");
        for (var uniform : Uniform.values()) {
            var type = ModEntities.PEACEKEEPERS.get(uniform).get();
            var egg = (SpawnEggItem) ModItems.PEACEKEEPER_EGGS.get(uniform).get();
            if (type.getCategory() != MobCategory.CREATURE || egg.getType(null) != type) test.fail("Wrong egg " + uniform);
            var mob = test.spawn(type, 5, 2, 5);
            var data = MobGunData.from(mob);
            String gun = switch (uniform) {
                case CHINA, CHINA_UNHELMETED -> "qbz_95";
                case FRANCE, FRANCE_UNHELMETED -> "hk_416";
                case GHANA, GHANA_UNHELMETED -> "ak_47";
                default -> "m_4";
            };
            if (data == null || data.gunData() == null || data.gunData().ammo.get() <= 0
                    || !("superbwarfare:" + gun).equals(String.valueOf(ForgeRegistries.ITEMS.getKey(mob.getMainHandItem().getItem()))))
                test.fail("Missing loaded " + gun + " for " + uniform);
            int loaded = data.gunData().ammo.get();
            CompoundTag saved = mob.saveWithoutId(new CompoundTag());
            mob.discard();
            var restored = type.create(level);
            restored.load(saved);
            level.addFreshEntity(restored);
            if (restored.uniform != uniform || !restored.combat().skin.equals(uniform.skin)
                    || MobGunData.from(restored).gunData().ammo.get() != loaded
                    || restored.goalSelector.getAvailableGoals().stream().filter(g -> g.getGoal() instanceof GunShootGoal<?>).count() != 1)
                test.fail("Skin, magazine or shooting goal changed on reload " + uniform);
            restored.discard();
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "peacekeepers")
    public static void factionsAndDeaths(GameTestHelper test) {
        var level = test.getLevel();
        var player = test.makeMockPlayer();
        var ally = test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.FRANCE).get(), 4, 2, 4);
        for (var entry : ModEntities.TERRORISTS) {
            var enemy = test.spawn(entry.get(), 11, 2, 4);
            if (!enemy.canAttack(ally) || !ally.canAttack(enemy)) test.fail("One-way hostility " + enemy.role);
            enemy.discard();
        }
        var headshot = ModDamageTypes.causeGunFireHeadshotDamage(level.registryAccess(), player, player);
        for (var type : ModEntities.PEACEKEEPERS.values()) {
            var mob = test.spawn(type.get(), 10, 2, 10);
            if (mob.canAttack(ally) || mob.canAttack(player) || !mob.isAlliedTo(ally))
                test.fail("Invalid peacekeeper faction");
            mob.setHealth(1);
            mob.hurt(headshot, 7);
            if (!mob.headShattered() || !mob.hasDeathEffect()) test.fail("Headshot missed " + mob.uniform);
            mob.discard();
            var heavy = test.spawn(type.get(), 11, 2, 11);
            heavy.hurt(level.damageSources().generic(), 50);
            if (heavy.deathEffect() != DeathEffect.SHATTER) test.fail("Overkill missed " + heavy.uniform);
            heavy.discard();
            var normal = test.spawn(type.get(), 12, 2, 12);
            normal.hurt(level.damageSources().generic(), normal.getMaxHealth());
            if (normal.deathEffect() != DeathEffect.FALL && normal.deathEffect() != DeathEffect.SINGLE)
                test.fail("Normal death missed " + normal.uniform);
            normal.discard();
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "peacekeeper_combat", timeoutTicks = 155)
    public static void mutualFire(GameTestHelper test) {
        var soldier = test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.CHINA).get(), 5, 2, 11);
        var enemy = test.spawn(ModEntities.TERRORIST.get(), 16, 2, 11);
        for (var mob : List.of(soldier, enemy)) {
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
            mob.setHealth(200);
        }
        var blue = MobGunData.from(soldier).gunData();
        var red = MobGunData.from(enemy).gunData();
        int blueStart = blue.ammo.get(), redStart = red.ammo.get();
        test.succeedWhen(() -> {
            test.assertTrue(soldier.getTarget() == enemy && enemy.getTarget() == soldier, "Did not acquire each other");
            test.assertTrue(blue.ammo.get() < blueStart && red.ammo.get() < redStart, "No reciprocal gunfire");
            test.assertTrue(soldier.getHealth() < 200 && enemy.getHealth() < 200, "Shots did not connect");
            // A surviving pair can keep exchanging fire and call reinforcements
            // from the neighbouring pursuit test, even across its platform.
            soldier.discard();
            enemy.discard();
        });
    }
}
