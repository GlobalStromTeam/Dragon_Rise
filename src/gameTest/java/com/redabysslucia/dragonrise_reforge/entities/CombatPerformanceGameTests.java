package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.projectile.CannonShellEntity;
import com.atsuishio.superbwarfare.world.saveddata.ProjectileChunkSavedData;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.PeacekeeperEntity.Uniform;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class CombatPerformanceGameTests {
    @GameTest(template = "dr_sbw_floor", batch = "combat_budget")
    public static void budgetsRefresh(GameTestHelper test) {
        var frame = CombatWork.of(test.getLevel());
        for (int i = 0; i < 16; i++) test.assertTrue(frame.path(), "Missing path allowance");
        test.assertTrue(!frame.path(), "Unbounded path requests");
        for (int i = 0; i < 5; i++) test.assertTrue(frame.coverPlan(), "Missing cover allowance");
        test.assertTrue(!frame.coverPlan(), "Unbounded cover requests");
        test.runAfterDelay(2, () -> {
            var next = CombatWork.of(test.getLevel());
            test.assertTrue(frame != next && next.coverPlan() && next.path(), "Planning stalled across ticks");
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "combat_sight")
    public static void recheckBeforeFiring(GameTestHelper test) {
        var soldier = test.spawn(ModEntities.PEACEKEEPERS.get(Uniform.CHINA).get(), 6, 2, 10);
        var enemy = test.spawn(ModEntities.TERRORIST.get(), 16, 2, 10);
        soldier.setNoAi(true);
        enemy.setNoAi(true);
        var senses = soldier.combat().senses;
        senses.tick();
        test.assertTrue(soldier.getTarget() == enemy, "Missing contact");
        test.runAfterDelay(1, () -> {
            test.setBlock(11, 2, 10, Blocks.OBSIDIAN);
            test.setBlock(11, 3, 10, Blocks.OBSIDIAN);
            senses.tick();
            test.assertTrue(!senses.infantrySight(enemy, soldier.getEyePosition(), CombatSenses.aimPoint(enemy), true),
                    "Stale sight permitted a shot through a new wall");
            soldier.discard();
            enemy.discard();
            test.succeed();
        });
    }

    private static CannonShellEntity shell(GameTestHelper test, Entity owner, Vec3 start, Vec3 motion) {
        var shot = new CannonShellEntity(com.atsuishio.superbwarfare.init.ModEntities.CANNON_SHELL.get(), test.getLevel());
        shot.setOwner(owner);
        shot.setNoHitTicks(10);
        shot.setPos(start);
        shot.setDeltaMovement(motion);
        return shot;
    }

    @GameTest(template = "dr_sbw_floor", batch = "combat_projectile", setupTicks = 10)
    public static void npcShellBoundary(GameTestHelper test) {
        var level = test.getLevel();
        var gunner = test.spawn(ModEntities.TERRORIST.get(), 5, 2, 5);
        var start = test.absolutePos(new BlockPos(8, 220, 8)).getCenter();
        var data = ProjectileChunkSavedData.get(level);
        long[] before = data.save(new CompoundTag()).getLongArray("LoadedChunks");
        var near = shell(test, gunner, start, new Vec3(0, 0, 3));
        var far = shell(test, gunner, start, new Vec3(2048, 0, 0));
        var player = shell(test, test.makeMockPlayer(), start, new Vec3(0, 0, 3));
        try {
            near.tick();
            test.assertTrue(!near.isRemoved() && near.position().distanceToSqr(start.add(0, 0, 3)) < .001,
                    "NPC shell did not travel normally in loaded terrain");
            double cutoff = LoadedFlight.limit(level, start, far.getDeltaMovement());
            test.assertTrue(cutoff > 0 && cutoff < 1, "No unloaded border in test");
            int boundary = (int)Math.round(start.x + 2048 * cutoff);
            far.tick();
            test.assertTrue(far.isRemoved() && far.getX() < boundary && far.getX() > boundary - .1
                    && !level.hasChunk(boundary >> 4, ((int)Math.floor(start.z)) >> 4), "Shell crossed the border");
            test.assertTrue(Arrays.equals(before, data.save(new CompoundTag()).getLongArray("LoadedChunks")),
                    "NPC requested a chunk ticket");
            player.tick();
            long here = new ChunkPos(BlockPos.containing(player.position())).toLong();
            test.assertTrue(!player.isRemoved() && Arrays.stream(data.save(new CompoundTag())
                    .getLongArray("LoadedChunks")).anyMatch(key -> key == here), "Player lost shell tickets");
            test.succeed();
        } finally {
            near.discard();
            far.discard();
            player.discard();
            gunner.discard();
        }
    }
}
