package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.init.ModDamageTypes;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion.Injury;
import com.redabysslucia.dragonrise_reforge.client.particle.FractureMesh;
import com.redabysslucia.dragonrise_reforge.client.particle.PeacekeeperMesh.Style;
import com.redabysslucia.dragonrise_reforge.entities.TerroristEntity.DeathEffect;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3f;

import java.util.BitSet;
import java.util.EnumSet;
import java.util.List;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class CivilianDeathGameTests {
    @GameTest(template = "dr_sbw_floor", batch = "civilian_death")
    public static void civilianDeathEffects(GameTestHelper test) {
        var level = test.getLevel();
        var player = test.makeMockPlayer();
        player.setItemInHand(InteractionHand.MAIN_HAND, Items.DIAMOND_SWORD.getDefaultInstance());
        var headshot = ModDamageTypes.causeGunFireHeadshotDamage(level.registryAccess(), player, player);
        var hit = level.damageSources().generic();
        for (var type : List.of(ModEntities.CIVILIAN_MALE.get(), ModEntities.CIVILIAN_FEMALE.get())) {
            for (int i = 1; i <= 4; i++) {
                var mob = test.spawn(type, 9, 2, 10);
                var saved = mob.saveWithoutId(new CompoundTag());
                saved.putInt("SkinVariant", i);
                mob.load(saved);
                var skin = mob.skin();
                var name = (mob.female() ? "female_" : "male_") + i;
                if (!skin.getPath().equals("textures/entity/civilian/" + name + ".png"))
                    test.fail("Wrong civilian texture before death: " + skin);
                mob.hurt(headshot, 1);
                if (!mob.isAlive() || mob.hasDeathEffect()) test.fail("Nonlethal hit detached fragments");
                mob.invulnerableTime = 0;
                mob.hurt(i % 2 == 0 ? headshot : hit, 100);
                var expected = i % 2 == 0 ? DeathEffect.HEADSHOT : DeathEffect.SHATTER;
                if (mob.isAlive() || !mob.hasDeathEffect() || mob.death.deathEffect() != expected)
                    test.fail("Wrong death mode for " + name + ": " + mob.death.deathEffect());
                mob.die(hit);
                if (!mob.skin().equals(skin) || mob.death.deathEffect() != expected)
                    test.fail("Repeated death changed fragments or skin");
                mob.discard();
            }
            var critical = test.spawn(type, 9, 2, 10);
            ForgeHooks.getCriticalHit(player, critical, true, 1.5f);
            critical.hurt(level.damageSources().playerAttack(player), 100);
            if (critical.death.deathEffect() != DeathEffect.CRITICAL)
                test.fail("Critical hit must take precedence over overkill");
            critical.discard();

            var normal = EnumSet.noneOf(DeathEffect.class);
            for (int i = 1; i <= 32 && normal.size() < 2; i++) {
                var mob = test.spawn(type, 9, 2, 10);
                mob.getRandom().setSeed(0x9e3779b97f4a7c15L * i);
                mob.hurt(hit, mob.getMaxHealth());
                normal.add(mob.death.deathEffect());
                mob.discard();
            }
            if (!normal.equals(EnumSet.of(DeathEffect.FALL, DeathEffect.SINGLE)))
                test.fail("Missing intact or single-limb civilian death: " + normal);
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_death")
    public static void civilianFragmentTextures(GameTestHelper test) {
        for (var style : List.of(Style.CLASSIC, Style.SLIM)) {
            BitSet intact = skinPixels(test, style, Injury.INTACT);
            // Head, torso, two legs and two arms, including each part's clothing layer.
            if (intact.cardinality() != (style == Style.SLIM ? 3136 : 3264))
                test.fail("Wrong arm width or missing skin layer: " + style);
            for (var mode : Injury.values()) {
                if (!skinPixels(test, style, mode).equals(intact))
                    test.fail("Lost or shifted pixels after " + mode + " on " + style);
            }
        }
        test.succeed();
    }

    private static BitSet skinPixels(GameTestHelper test, Style style, Injury mode) {
        var result = new BitSet(64 * 64);
        for (var piece : FragmentMotion.burst(Vec3.ZERO, 0, new Vector3f(), 471L, 0, 0, mode)) {
            for (var section : FractureMesh.of(piece, style)) {
                for (var face : section.skin()) {
                    if (face.u() < 0 || face.v() < 0 || face.u() + face.width() > 64 || face.v() + face.height() > 64)
                        test.fail("Fragment outside skin atlas: " + section.part());
                    for (int y = 0; y < face.height(); y++) {
                        int start = (face.v() + y) * 64 + face.u();
                        int end = start + face.width();
                        int used = result.nextSetBit(start);
                        if (used >= 0 && used < end) test.fail("Overlapping skin UV: " + section.part());
                        result.set(start, end);
                    }
                }
            }
        }
        return result;
    }
}
