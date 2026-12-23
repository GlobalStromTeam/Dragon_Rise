package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.FireMode;
import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class InfantryFireGameTests {
    @GameTest(template = "dr_sbw_floor", batch = "rifle_close", timeoutTicks = 325)
    public static void close(GameTestHelper test) { exercise(test, 12, false, false); }

    @GameTest(template = "dr_sbw_floor", batch = "rifle_close_wall", timeoutTicks = 325)
    public static void closeCover(GameTestHelper test) { exercise(test, 12, true, false); }

    @GameTest(template = "dr_sbw_floor", batch = "rifle_far", timeoutTicks = 325)
    public static void far(GameTestHelper test) { exercise(test, 36, false, false); }

    @GameTest(template = "dr_sbw_floor", batch = "rifle_far_wall", timeoutTicks = 325)
    public static void farCover(GameTestHelper test) { exercise(test, 36, true, false); }

    @GameTest(template = "dr_sbw_floor", batch = "rifle_semi", timeoutTicks = 325)
    public static void semi(GameTestHelper test) { exercise(test, 12, false, true); }

    // Keep these comparisons on the same default loadout even when the spawn pool contains other guns.
    private static MobGunData rifle(TerroristEntity soldier) {
        var data = MobGunData.from(soldier);
        if (!data.getSelection().key.equals("rifleman")) {
            for (int i = 0; i < 128; i++) {
                var entry = data.roll();
                if (entry.key.equals("rifleman")) {
                    data.equipNew(entry);
                    break;
                }
            }
        }
        return data;
    }

    private static void exercise(GameTestHelper test, int range, boolean pillar, boolean semi) {
        var player = AirRaidGameTests.player(test);
        var origin = test.absolutePos(new BlockPos(11, 7, 11));
        for (int x = -14; x <= 14; x++) for (int z = -14; z <= 41; z++)
            test.getLevel().setBlock(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
        if (pillar) for (int i = 0; i < 3; i++)
            test.getLevel().setBlock(origin.offset(2, i, 4), Blocks.STONE.defaultBlockState(), 2);
        var pos = Vec3.atBottomCenterOf(origin.south(range));
        player.setPos(pos);
        var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 7, 11);
        var data = rifle(npc);
        var gun = data.gunData();
        if (semi) gun.selectedFireMode.set(0);
        var log = new ArrayList<Integer>();
        int mag = gun.ammo.get(), reserve = gun.countBackupAmmo(npc);
        var trial = new Object() { int seen = -1, empty = -1, previous = mag, hits; boolean reload, covered; };
        test.onEachTick(() -> {
            if (player.getHealth() < 1000) trial.hits++;
            int rounds = gun.ammo.get();
            if (rounds < trial.previous || trial.previous == 0 && rounds == mag - 1) log.add(npc.tickCount);
            trial.previous = rounds;
            player.setHealth(1000);
            player.setPos(pos);
            player.setDeltaMovement(Vec3.ZERO);
            if (npc.getTarget() == player && trial.seen < 0) trial.seen = npc.tickCount;
            trial.covered |= npc.combat().movement.usingCover();
            if (gun.ammo.get() == 0 && trial.empty < 0) trial.empty = npc.tickCount;
            trial.reload |= gun.reloading();
            if (npc.tickCount < 285 && log.size() < mag + 3) return;
            System.out.println("RIFLE d=" + range + " pillar=" + pillar + " mode=" + gun.selectedFireModeInfo().mode
                    + " aim=" + data.getAimTime() + " mag=" + mag + " seen=" + trial.seen + " covered=" + trial.covered
                    + " empty=" + trial.empty + " reload=" + trial.reload + " spare=" + reserve + "->" + gun.countBackupAmmo(npc)
                    + " hits=" + trial.hits + " shots=" + log);
            int backup = gun.countBackupAmmo(npc);
            npc.discard();
            AirRaidGameTests.remove(player);
            test.assertTrue(trial.seen > 0 && log.size() > 3, "No engagement");
            test.assertTrue(gun.selectedFireModeInfo().mode == (semi ? FireMode.SEMI : FireMode.AUTO), "Selector changed");
            if (range == 12 || !pillar) {
                int delay = log.get(0) - trial.seen + 1;
                test.assertTrue(delay == (range == 12 ? 5 : data.getAimTime()), "Aim delay " + delay);
                int step = semi ? 4 + (int)Math.ceil(data.getSemiFireInterval() / 50.0) : 4;
                for (int i = 1; i < Math.min(mag, log.size()); i++)
                    test.assertTrue(log.get(i) - log.get(i - 1) == step, "Unexpected cadence " + log);
                if (!semi) test.assertTrue(log.size() > mag && trial.reload && backup == reserve - mag
                        && trial.empty == log.get(mag - 1) && log.get(mag) - trial.empty == 64, "Magazine/reload");
            } else test.assertTrue(trial.covered, "Long-range cover disabled");
            if (range == 12) test.assertTrue(trial.hits > 0, "Never hit the player");
            test.succeed();
        });
    }
    @GameTest(template = "dr_sbw_floor", batch = "rifle_clearance", timeoutTicks = 155)
    public static void clearance(GameTestHelper test) {
        var p = AirRaidGameTests.player(test);
        var origin = test.absolutePos(new BlockPos(11, 3, 4));
        for (int x = -6; x <= 6; x++) for (int z = -2; z <= 16; z++)
            test.getLevel().setBlock(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
        var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 3, 4);
        var gun = rifle(npc).gunData();
        npc.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        var state = new Object() { int rounds, t; TerroristEntity friend; };
        p.setPos(Vec3.atBottomCenterOf(origin.south(12)));
        test.onEachTick(() -> {
            int t = ++state.t;
            if (t == 20 || t == 50) {
                if (t == 20) {
                    state.rounds = gun.ammo.get();
                    test.assertTrue(state.rounds < 30 && state.rounds > 0, "Not firing before obstruction");
                } else test.assertTrue(gun.ammo.get() == state.rounds, "Fired through wall");
                for (int x = -2; x <= 2; x++) for (int y = 0; y < 4; y++)
                    test.getLevel().setBlock(origin.offset(x, y, 5),
                            (t == 20 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
                if (t == 50) {
                    state.friend = test.spawn(ModEntities.TERRORIST.get(), 11, 3, 9);
                    state.friend.setNoAi(true);
                }
            }
            if (t == 80) {
                test.assertTrue(gun.ammo.get() == state.rounds, "Fired through teammate");
                state.friend.discard();
            }
            if (t == 104) {
                test.assertTrue(gun.ammo.get() < state.rounds, "Did not resume after clearance");
                p.setGameMode(GameType.CREATIVE);
                state.rounds = gun.ammo.get();
            }
            if (t == 132) {
                test.assertTrue(gun.ammo.get() == state.rounds, "Continued after invalidation");
                npc.discard();
                AirRaidGameTests.remove(p);
                System.out.println("RIFLE wall, teammate, resumption and creative checks passed");
                test.succeed();
            }
        });
    }
}
