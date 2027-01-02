package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.atsuishio.superbwarfare.entity.projectile.ProjectileEntity;
import com.atsuishio.superbwarfare.entity.projectile.SmokeDecoyEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class PartialCoverGameTests {
    private enum Case { SLAB, ROOF, HEAD, WALL, ALLY, SMOKE }
    private static final BlockPos START = new BlockPos(11, 26, 5);

    @GameTest(template = "dr_sbw_floor", batch = "npc_slab", timeoutTicks = 470)
    public static void onSlab(GameTestHelper t) { range(t, Case.SLAB); }
    @GameTest(template = "dr_sbw_floor", batch = "npc_roof", timeoutTicks = 470)
    public static void roofEdge(GameTestHelper t) { range(t, Case.ROOF); }
    @GameTest(template = "dr_sbw_floor", batch = "npc_head", timeoutTicks = 470)
    public static void headOnly(GameTestHelper t) { range(t, Case.HEAD); }
    @GameTest(template = "dr_sbw_floor", batch = "npc_wall", timeoutTicks = 470)
    public static void sealed(GameTestHelper t) { range(t, Case.WALL); }
    @GameTest(template = "dr_sbw_floor", batch = "npc_ally", timeoutTicks = 470)
    public static void friendly(GameTestHelper t) { range(t, Case.ALLY); }
    @GameTest(template = "dr_sbw_floor", batch = "npc_smoke", timeoutTicks = 470)
    public static void obscured(GameTestHelper t) { range(t, Case.SMOKE); }

    private static void range(GameTestHelper test, Case scene) {
        var field = new AirRaidGameTests.TestField(test, START);
        field.fill(-4, -1, -2, 4, -1, 26, Blocks.STONE);
        field.fill(-4, 0, -2, 4, 8, 26, Blocks.AIR);
        if (scene == Case.SLAB) {
            field.fill(-2, 0, 23, 2, 0, 25, Blocks.STONE);
            field.fill(-2, 1, 23, 2, 1, 25, Blocks.STONE_SLAB);
        } else if (scene == Case.ROOF) {
            field.fill(-2, 0, 23, 2, 4, 25, Blocks.STONE);
            field.fill(-2, 5, 23, 2, 5, 23, Blocks.STONE);
        } else {
            field.fill(-3, 0, 23, 3, 0, 23, Blocks.STONE);
            field.fill(-3, 1, 23, 3, 1, 23, scene == Case.WALL ? Blocks.STONE : Blocks.STONE_SLAB);
        }
        field.player.setPos(Vec3.atBottomCenterOf(field.origin.south(24)).add(0,
                scene == Case.SLAB ? 1.5 : scene == Case.ROOF ? 5 : 0, 0));
        AirRaidGameTests.onLoadedRange(test, field.origin, field.origin.south(25), field::close, () -> trial(field, scene));
    }

    private static Runnable trial(AirRaidGameTests.TestField field, Case scene) {
        var test = field.test;
        var p = field.player;
        boolean shoot = scene == Case.SLAB || scene == Case.HEAD || scene == Case.ROOF;
        var npc = test.spawn(ModEntities.TERRORIST.get(), START);
        npc.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        InfantryFireGameTests.rifle(npc);
        var tag = npc.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        tag.putFloat("DrSpreadMultiplier", 0);
        npc.load(tag);
        var ally = scene == Case.ALLY ? test.spawn(ModEntities.TERRORIST.get(), START.south(10)) : null;
        if (ally != null) ally.setNoAi(true);
        var smoke = new SmokeDecoyEntity(test.getLevel());
        if (scene == Case.SMOKE) {
            smoke.setPos(Vec3.atCenterOf(field.origin.south(12).above()));
            smoke.setNoGravity(true);
            smoke.setReleaseSmoke(true);
            smoke.setIgniteTime(0);
            smoke.setLife(190);
            test.getLevel().addFreshEntity(smoke);
        }
        boolean chest = CombatSenses.clear(npc, npc.getEyePosition(), CombatSenses.aimPoint(p));
        boolean eyes = npc.hasLineOfSight(p) && p.hasLineOfSight(npc);
        var live = MobGunData.from(npc).gunData();
        int mag = live.ammo.get();
        return new Runnable() {
            int t, first, hit;
            @Override public void run() {
                t++;
                if (first == 0 && live.ammo.get() < mag) first = t;
                var damage = p.getLastDamageSource();
                if (p.getHealth() < p.getMaxHealth() && damage != null
                        && damage.getDirectEntity() instanceof ProjectileEntity round && round.getOwner() == npc) hit = t;
                if (hit == 0 && t < 105) return;
                String result = "PARTIAL " + scene + " chest=" + chest + " eyes=" + eyes
                        + " shot=" + first + " hit=" + hit + " HP=" + p.getHealth();
                System.out.println(result);
                boolean ok = (scene == Case.WALL ? !eyes : eyes) && (chest == (scene == Case.SLAB))
                        && (shoot ? first > 0 && hit >= first : first == 0 && hit == 0 && p.getHealth() == p.getMaxHealth());
                npc.discard();
                if (ally != null) ally.discard();
                smoke.discard();
                field.close();
                test.assertTrue(ok, result);
                test.succeed();
            }
        };
    }
}
