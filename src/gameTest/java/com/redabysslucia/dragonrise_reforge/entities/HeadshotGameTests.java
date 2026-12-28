package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.projectile.ProjectileEntity;
import com.atsuishio.superbwarfare.init.ModDamageTypes;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.particle.BloodStains;
import com.redabysslucia.dragonrise_reforge.client.particle.FractureMesh;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion.Injury;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion.Part;
import com.redabysslucia.dragonrise_reforge.entities.TerroristEntity.DeathEffect;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3f;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class HeadshotGameTests {
    private static TerroristEntity target(GameTestHelper t, float max, float health) {
        var mob = t.spawn(ModEntities.TERRORIST.get(), 9, 2, 9);
        mob.getAttribute(Attributes.ARMOR).setBaseValue(0);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(max);
        mob.setHealth(health);
        return mob;
    }

    private static ProjectileEntity bullet(GameTestHelper t, float power) {
        var projectile = new ProjectileEntity(com.atsuishio.superbwarfare.init.ModEntities.PROJECTILE.get(), t.getLevel());
        projectile.setDamage(power);
        projectile.setHeadShot(1);
        projectile.setBypassArmorRate(.25f);
        return projectile;
    }

    private static void check(GameTestHelper t, TerroristEntity mob, boolean shattered, String reason) {
        var kind = mob.deathEffect();
        t.assertTrue(mob.isDeadOrDying() && (shattered ? kind == DeathEffect.HEADSHOT
                : kind == DeathEffect.HEADSHOT_POOL || kind == DeathEffect.HEADSHOT_REAR), reason + ": " + kind);
        var tag = mob.getEntityData().getNonDefaultValues();
        t.assertTrue(tag != null && tag.stream().anyMatch(v -> v.value() instanceof net.minecraft.nbt.CompoundTag n
                && n.getByte("Kind") == kind.ordinal() && n.contains("Y")), "Missing synchronized death kind");
        mob.die(t.getLevel().damageSources().generic());
        t.assertTrue(mob.deathEffect() == kind, "Duplicate death rerolled");
        mob.discard();
    }

    @GameTest(template = "dr_sbw_floor", batch = "headshot_power")
    public static void fullAndWounded(GameTestHelper t) {
        for (int power : new int[]{5, 24, 100}) {
            for (float rate : new float[]{0, .25f, 1}) {
                float max = Math.min(power-1, 20);
                for (boolean full : new boolean[]{true,false}) {
                    var mob = target(t, max, full ? max : max-1);
                    var round = bullet(t, power);
                    round.setBypassArmorRate(rate);
                    round.performDamage(mob, power, true);
                    check(t, mob, full, "power=" + power + " rate=" + rate + " full=" + full);
                }
            }
        }
        var body = target(t, 20, 2);
        bullet(t,100).performDamage(body,100,false);
        t.assertTrue(body.isDeadOrDying() && !body.headShattered()
                && body.deathEffect() == DeathEffect.SHATTER, "Body hit changed");
        body.discard();
        t.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "headshot_identity")
    public static void sameTickDifferentBullets(GameTestHelper t) {
        var reg = t.getLevel().registryAccess();
        var a = bullet(t, 24);
        var b = bullet(t, 100);
        var shooter = t.makeMockPlayer();
        var first = ModDamageTypes.causeGunFireHeadshotAbsoluteDamage(reg,a,shooter);
        var second = ModDamageTypes.causeGunFireHeadshotDamage(reg,b,shooter);
        var mob = target(t,20,20);
        mob.hurt(first,6);
        t.assertTrue(mob.getHealth() == 14 && !mob.hasDeathEffect(), "First segment changed damage");
        mob.invulnerableTime = 0;
        mob.hurt(second,100);
        check(t,mob,false,"Different projectile inherited first bullet");
        var unconfirmed = target(t,20,20);
        unconfirmed.setHealth(0);
        unconfirmed.die(second);
        check(t,unconfirmed,false,"Missing pre-hit health");
        var later = target(t,20,20);
        later.hurt(first,6);
        t.runAfterDelay(2, () -> {
            later.invulnerableTime = 0;
            later.hurt(ModDamageTypes.causeGunFireHeadshotDamage(reg,a,shooter),18);
            check(t,later,false,"Stale split");
            t.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "headshot_variants")
    public static void finishingVariants(GameTestHelper t) {
        int pools = 0;
        for (int i=1; i<=64; i++) {
            var mob = target(t,20,19);
            mob.getRandom().setSeed(0x9e3779b97f4a7c15L * i);
            bullet(t,100).performDamage(mob,100,true);
            check(t,mob,false,"High-power finishing shot " + i);
            if (mob.deathEffect() == DeathEffect.HEADSHOT_POOL) pools++;
        }
        t.assertTrue(pools > 0 && pools < 64, "Missing finishing variant");
        System.out.println("[DR death] 64 finishing shots: pool=" + pools + ", rear=" + (64-pools));
        t.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "headshot_shapes")
    public static void attachedHeadAndPool(GameTestHelper t) {
        var level = t.getLevel();
        var origin = Vec3.atBottomCenterOf(t.absolutePos(new BlockPos(11,2,11)));
        for (var injury : new Injury[]{Injury.HEADSHOT_POOL, Injury.HEADSHOT_REAR}) {
            var pieces = FragmentMotion.burst(origin, 25, new Vector3f(0,.25f,-.12f), 93L,30,12,injury);
            var body = pieces.get(0);
            var mesh = FractureMesh.of(body);
            t.assertTrue(pieces.size() == 1 && mesh.size() == 6 && body.lifetime == 400, "Unexpected pieces");
            var head = mesh.stream().filter(s -> s.part() == Part.HEAD).findFirst().orElseThrow();
            t.assertTrue(head.tissue().isEmpty() == (injury == Injury.HEADSHOT_POOL), "Wrong rear style");
            t.assertTrue(head.tissue().stream().allMatch(f -> f.origin().z > 0 && Math.abs(f.origin().x) < 4),
                    "Rear detail escaped outline");
            var marks = new BloodStains();
            for (int tick=1; tick<=50; tick++) {
                body.step(level);
                body.leaveStain(level,marks,tick);
                if (body.fallProgress(1) < 1) t.assertTrue(marks.patches().isEmpty(), "Midair pool");
            }
            int size = marks.patches().stream().mapToInt(p -> p.pixels.size()).sum();
            t.assertTrue(injury == Injury.HEADSHOT_POOL ? size > 300 && size < 510 : size > 0 && size < 150,
                    injury + " surface area " + size);
            t.assertTrue(marks.patches().stream().flatMap(p -> p.pixels.stream())
                    .allMatch(p -> Math.abs(p.y()-origin.y-.002)<.00001), "Stain off floor");
            System.out.println("[DR death] " + injury + " pixels=" + size + " pieces=" + pieces.size()
                    + " sections=" + mesh.size() + " rear faces=" + head.tissue().size());
        }
        var local = new BlockPos(11,4,11);
        t.setBlock(local, Blocks.STONE_SLAB);
        var pos = t.absolutePos(local);
        var stains = new BloodStains();
        stains.pool(level, Vec3.atCenterOf(pos).add(.4,0,.4), 12, true);
        t.assertTrue(stains.patches().size() == 1, "Spilled over unsupported slab");
        var patch = stains.patches().iterator().next();
        t.assertTrue(patch.pixels.stream().allMatch(p -> Math.abs(p.y()-pos.getY()-.502)<.00001), "Slab height");
        t.setBlock(local, Blocks.AIR);
        t.assertTrue(!patch.visible(level), "Floating stain after breaking slab");
        t.succeed();
    }
}
