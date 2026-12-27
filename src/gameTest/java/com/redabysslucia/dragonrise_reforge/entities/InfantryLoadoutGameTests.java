package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.FireMode;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.data.gun.GunType;
import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class InfantryLoadoutGameTests {
    private static final Map<String, Integer> WEIGHTS = Map.of(
            "rifleman", 60, "marksman", 18, "support", 13, "bolt_rifle", 8, "hunter", 1);

    @GameTest(template = "dr_sbw_floor", batch = "rifle_spawns", timeoutTicks = 120)
    public static void spawnPool(GameTestHelper test) {
        var issued = new HashMap<String, Integer>();
        var rolled = new HashMap<String, Integer>();
        var state = new Object() { int count; };
        test.onEachTick(() -> {
            for (int i = 0; i < 12; i++) {
                var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 3, 4);
                var data = MobGunData.from(npc);
                var entry = data.getSelection();
                test.assertTrue(entry != null && WEIGHTS.getOrDefault(entry.key, -1) == entry.spawn.weight,
                        "Unexpected loadout " + entry);
                test.assertTrue(entry.spawn.id.equals(ForgeRegistries.ITEMS.getKey(npc.getMainHandItem().getItem()).toString())
                        && data.gunData().ammo.get() > 0, "Wrong gun or no ammo " + entry.key);
                issued.merge(entry.key, 1, Integer::sum);
                if (state.count++ == 0) {
                    for (int j = 0; j < 50000; j++) rolled.merge(data.roll().key, 1, Integer::sum);
                    WEIGHTS.forEach((key, weight) -> test.assertTrue(
                            Math.abs(rolled.getOrDefault(key, 0) - weight * 500) < Math.max(150, weight * 35),
                            "Wrong SBW roll distribution " + rolled));
                }
                npc.discard();
            }
            if (state.count < 300) return;
            System.out.println("LOADOUT spawned=" + issued + " rolls=" + rolled);
            test.assertTrue(issued.getOrDefault("rifleman", 0) > 120 && issued.size() >= 4,
                    "Spawn distribution " + issued);
            test.succeed();
        });
    }

    static MobGunData equip(TerroristEntity npc, String key) {
        var data = MobGunData.from(npc);
        if (key.equals(data.getSelection().key)) return data;
        for (int i = 0; i < data.data.guns.size(); i++) {
            var spawn = data.data.guns.get(i).value;
            if (!key.equals(spawn.key)) continue;
            data.equipNew(new MobGunData.Selection(i, key, spawn));
            return data;
        }
        throw new AssertionError("Missing loadout " + key);
    }

    @GameTest(template = "dr_sbw_floor", batch = "rifle_saved")
    public static void preservation(GameTestHelper test) {
        var level = test.getLevel();
        var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 3, 4);
        var original = equip(npc, "rifleman").gunData();
        original.ammo.set(3);
        original.save();
        var assigned = npc.getMainHandItem().copy();
        var tag = npc.saveWithoutId(new CompoundTag());
        npc.discard();
        var saved = ModEntities.TERRORIST.get().create(level);
        saved.load(tag);
        test.assertTrue(level.addFreshEntity(saved) && MobGunData.from(saved).getSelection().key.equals("rifleman")
                && MobGunData.from(saved).gunData().ammo.get() == 3, "Reissued saved gun");
        saved.discard();
        for (var stack : new ItemStack[]{assigned, new ItemStack(Items.DIAMOND_SWORD)}) {
            var custom = ModEntities.TERRORIST.get().create(level);
            custom.setPos(npc.position());
            stack.getOrCreateTag().putBoolean("Preserve", true);
            custom.setItemInHand(InteractionHand.MAIN_HAND, stack.copy());
            test.assertTrue(level.addFreshEntity(custom) && ItemStack.matches(stack, custom.getMainHandItem()),
                    "Replaced explicit item " + stack);
            if (stack == assigned) test.assertTrue(MobGunData.from(custom).getSelection().key.equals("rifleman"),
                    "Could not rebind assigned gun");
            custom.discard();
        }
        for (var type : ModEntities.TERRORISTS) {
            if (type == ModEntities.TERRORIST) continue;
            var special = test.spawn(type.get(), 11, 3, 4);
            var data = MobGunData.from(special);
            var expected = switch (special.role) {
                case DRIVER, PILOT -> Set.of("sidearm");
                case ANTI_AIR -> Set.of("igla");
                case ANTI_TANK -> Set.of("rpg");
                case SNIPER -> Set.of("mosin", "svd");
                default -> Set.of();
            };
            test.assertTrue(data != null && data.getSelection() != null && expected.contains(data.getSelection().key),
                    "Role changed " + special.role);
            special.discard();
        }
        System.out.println("LOADOUT preserved saved AK, explicit items and special roles");
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "pool_fallback", timeoutTicks = 80)
    public static void fallback(GameTestHelper test) {
        var player = AirRaidGameTests.player(test);
        var origin = test.absolutePos(new BlockPos(11, 7, 4));
        for (int x = -3; x <= 3; x++) for (int z = -2; z <= 14; z++)
            test.getLevel().setBlock(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
        player.setPos(Vec3.atBottomCenterOf(origin.south(12)));
        var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 7, 4);
        npc.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        var data = equip(npc, "rifleman");
        var gun = data.gunData();
        // Same item, but SBW's fallback category. It must use the normal configured aim time.
        gun.propertyOverrideString.set("{\"GunType\":\"Special\",\"RPM\":300}");
        gun.invalidateProperties();
        int initial = gun.ammo.get();
        var trial = new Object() { int seen = -1; };
        test.onEachTick(() -> {
            if (trial.seen < 0 && npc.getTarget() == player) trial.seen = npc.tickCount;
            if (gun.ammo.get() == initial && npc.tickCount < 60) return;
            int delay = npc.tickCount - trial.seen + 1;
            npc.discard();
            AirRaidGameTests.remove(player);
            System.out.println("LOADOUT fallback=" + gun.get(GunProp.GUN_TYPE) + " aim=" + delay);
            test.assertTrue(gun.get(GunProp.GUN_TYPE) == GunType.SPECIAL && trial.seen > 0
                    && delay == data.getAimTime() && gun.ammo.get() < initial, "Special category bypassed aim time");
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "pool_rifle", timeoutTicks = 930)
    public static void rifle(GameTestHelper t) { exercise(t, "rifleman", GunType.RIFLE, 30); }

    @GameTest(template = "dr_sbw_floor", batch = "pool_semi", timeoutTicks = 930)
    public static void marksman(GameTestHelper t) { exercise(t, "marksman", GunType.RIFLE, 10); }

    @GameTest(template = "dr_sbw_floor", batch = "pool_support", timeoutTicks = 930)
    public static void support(GameTestHelper t) { exercise(t, "support", GunType.MACHINE_GUN, 40); }

    @GameTest(template = "dr_sbw_floor", batch = "pool_bolt", timeoutTicks = 930)
    public static void bolt(GameTestHelper t) { exercise(t, "bolt_rifle", GunType.SNIPER, 5); }

    @GameTest(template = "dr_sbw_floor", batch = "pool_single", timeoutTicks = 930)
    public static void single(GameTestHelper t) { exercise(t, "hunter", GunType.SNIPER, 1); }

    private static void exercise(GameTestHelper test, String key, GunType type, int mag) {
        var field = new AirRaidGameTests.TestField(test, new BlockPos(11, 7, 4));
        field.fill(-5, -1, -3, 5, -1, 15, Blocks.STONE);
        AirRaidGameTests.onLoadedRange(test, field.origin, field.origin.south(12), field::close,
                () -> trial(field, key, type, mag));
    }

    private static Runnable trial(AirRaidGameTests.TestField field, String key, GunType type, int mag) {
        var test = field.test;
        var player = field.player;
        var pos = Vec3.atBottomCenterOf(field.origin.south(12));
        player.setPos(pos);
        var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 7, 4);
        npc.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        var data = equip(npc, key);
        var gun = data.gunData();
        var mode = gun.selectedFireModeInfo().mode;
        int loaded = gun.ammo.get(), reserve = gun.countBackupAmmo(npc);
        int bolt = gun.get(GunProp.BOLT_ACTION_TIME);
        var shots = new ArrayList<Integer>();
        var trial = new Object() { int ticks, hits, maxBolt; boolean reload, empty; };
        return () -> {
            if (player.getHealth() < 1000) trial.hits++;
            player.setHealth(1000);
            player.setPos(pos);
            player.setDeltaMovement(Vec3.ZERO);
            trial.maxBolt = Math.max(trial.maxBolt, gun.bolt.actionTimer.get());
            trial.reload |= gun.reloading();
            trial.empty |= gun.ammo.get() == 0;
            int left = gun.countBackupAmmo(npc);
            // Count total spent, including a shot on the same tick that the reload ended.
            int spent = loaded + reserve - left - gun.ammo.get();
            if (spent > shots.size()) shots.add(npc.tickCount);
            // Bound by server ticks too. A stalled mob must not leave a second
            // simulated player behind for the next pursuit test to target.
            if (++trial.ticks < 620 && npc.tickCount < 620 && (spent <= loaded || trial.hits < 2)) return;
            System.out.println("LOADOUT " + data.getSelection().spawn.id + " type=" + gun.get(GunProp.GUN_TYPE)
                    + " mode=" + mode + " rpm=" + gun.get(GunProp.RPM) + " bolt=" + bolt + "/" + trial.maxBolt
                    + " mag=" + loaded + " reserve=" + reserve + "->" + left + " hits=" + trial.hits
                    + " empty=" + trial.empty + " reload=" + trial.reload + " shots=" + shots);
            npc.discard();
            field.close();
            test.assertTrue(data.getSelection().key.equals(key) && loaded == mag && gun.get(GunProp.GUN_TYPE) == type,
                    "Unexpected loadout " + key);
            var expected = key.equals("support") || key.equals("rifleman") ? FireMode.AUTO : FireMode.SEMI;
            test.assertTrue(mode == expected && gun.selectedFireModeInfo().mode == expected
                    && (bolt > 0) == key.equals("bolt_rifle"), "Unexpected selector or bolt type " + key);
            test.assertTrue(trial.empty && trial.reload && left < reserve && shots.size() > mag && trial.hits >= 2,
                    "Did not fire, hit and resume after reloading " + key);
            test.assertTrue(bolt == 0 || trial.maxBolt >= bolt, "Missing bolt cycle " + key);
            int interval = (int)Math.ceil(1200.0 / (gun.get(GunProp.RPM) * gun.get(GunProp.RPM_MULTIPLIER))
                    + (mode == FireMode.SEMI ? data.getSemiFireInterval() / 50.0 : 0));
            for (int i = 1; i < mag; i++) {
                int gap = shots.get(i) - shots.get(i - 1);
                test.assertTrue(gap >= Math.max(interval, bolt), "Shot too soon " + key);
                if (mode == FireMode.AUTO && bolt == 0) test.assertTrue(gap == interval, "Burst gap " + key);
            }
            test.succeed();
        };
    }
}
