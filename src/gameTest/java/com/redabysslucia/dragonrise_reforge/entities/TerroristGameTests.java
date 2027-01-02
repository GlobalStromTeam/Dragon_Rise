package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.api.event.ProjectileHitEvent;
import com.atsuishio.superbwarfare.data.gun.FireMode;
import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.atsuishio.superbwarfare.data.mob_guns.MobGunState;
import com.atsuishio.superbwarfare.entity.ai.goal.GunShootGoal;
import com.atsuishio.superbwarfare.entity.projectile.CannonShellEntity;
import com.atsuishio.superbwarfare.entity.projectile.SmallCannonShellEntity;
import com.atsuishio.superbwarfare.entity.projectile.IglaMissileEntity;
import com.atsuishio.superbwarfare.entity.projectile.RpgRocketStandardEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModDamageTypes;
import com.mojang.authlib.GameProfile;
import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion;
import com.redabysslucia.dragonrise_reforge.client.particle.BloodStains;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion.Part;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion.Injury;
import com.redabysslucia.dragonrise_reforge.entities.TerroristEntity.DeathEffect;
import com.redabysslucia.dragonrise_reforge.client.particle.FractureMesh;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.DesertPyramidPiece;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.UUID;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class TerroristGameTests {
    // Fast shells can spawn and hit within one server tick, between GameTest polls.
    private static final HashMap<UUID, BlockPos> shellHits = new HashMap<>();
    private static final HashMap<UUID, UUID> armorHits = new HashMap<>();

    @SubscribeEvent
    public static void recordArmorHit(ProjectileHitEvent.HitEntity event) {
        if (!(event.getProjectile() instanceof CannonShellEntity || event.getProjectile() instanceof SmallCannonShellEntity))
            return;
        if (event.getOwner() == null || !(event.getOwner().getRootVehicle() instanceof VehicleEntity car)
                || !(car.getActiveDriver() instanceof TerroristEntity) || car.getGunData("Cannon").selectedAmmoType.get() != 0)
            return;
        var hit = event.getTarget();
        if (hit instanceof net.minecraftforge.entity.PartEntity<?> part) hit = part.getParent();
        if (hit instanceof VehicleEntity) armorHits.put(car.getUUID(), hit.getUUID());
    }

    @SubscribeEvent
    public static void recordShellHit(ProjectileHitEvent.HitBlock event) {
        if (!(event.getProjectile() instanceof CannonShellEntity || event.getProjectile() instanceof SmallCannonShellEntity))
            return;
        if (event.getOwner() != null && event.getOwner().getRootVehicle() instanceof VehicleEntity car
                && car.getActiveDriver() instanceof TerroristEntity && car.getGunData("Cannon").selectedAmmoType.get() == 1)
            shellHits.put(car.getUUID(), event.getPos().immutable());
    }

    private static boolean ordinary(TerroristEntity mob) {
        return mob.deathEffect() == DeathEffect.FALL || mob.deathEffect() == DeathEffect.SINGLE;
    }

    @GameTest(template = "dr_sbw_floor", batch = "death_modes")
    public static void weaponCriticalKills(GameTestHelper test) {
        var target = test.spawn(ModEntities.TERRORIST.get(), 9, 2, 11);
        var player = targetPlayer(test, target.position().add(0, 0, -1.5));
        player.setItemSlot(EquipmentSlot.MAINHAND, Items.DIAMOND_SWORD.getDefaultInstance());
        try {
            for (int i = 0; i < 4; i++) {
                var mob = i == 0 ? target : test.spawn(ModEntities.TERRORIST.get(), 9, 2, 11);
                mob.getAttribute(Attributes.ARMOR).setBaseValue(0);
                if (i == 1) mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(3);
                mob.setHealth(i == 2 ? mob.getMaxHealth() : 1);
                // Player.tick (which advances weapon cooldown and applies held-item attributes)
                // runs from ServerPlayer.doTick, normally driven by the connected player's packets.
                for (int tick = 0; tick < 24; tick++) player.doTick();
                if (player.getAttackStrengthScale(0.5f) < 0.99f || player.getAttributeValue(Attributes.ATTACK_DAMAGE) < 7)
                    test.fail("Test sword not equipped or charged");
                player.setPos(mob.position().add(0, 0, -1.5));
                player.setSprinting(false);
                player.setOnGround(i == 3);
                player.fallDistance = i == 3 ? 0 : 1;
                player.attack(mob);
                if (i == 2) {
                    if (!mob.isAlive() || mob.hasDeathEffect()) test.fail("Non-lethal critical detached a limb");
                    mob.invulnerableTime = 0;
                    mob.setHealth(1);
                    mob.hurt(test.getLevel().damageSources().playerAttack(player), 3);
                }
                if (!mob.isDeadOrDying()) test.fail("Sword failed to kill target " + i + ", HP " + mob.getHealth());
                if (i < 2 && mob.deathEffect() != DeathEffect.CRITICAL)
                    test.fail("Falling sword critical did not override normal or overkill death: " + mob.deathEffect());
                if (i >= 2 && !ordinary(mob)) test.fail("Normal strike incorrectly forced critical effect");
                mob.discard();
            }
        } finally {
            test.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "death_modes")
    public static void ordinaryDeaths(GameTestHelper test) {
        var deaths = java.util.EnumSet.noneOf(DeathEffect.class);
        for (int i = 1; i <= 32; i++) {
            var mob = test.spawn(ModEntities.TERRORIST.get(), 10, 2, 10);
            mob.getRandom().setSeed(0x9e3779b97f4a7c15L * i);
            mob.setHealth(1);
            mob.hurt(test.getLevel().damageSources().generic(), 3);
            if (!ordinary(mob)) test.fail("Unexpected regular kill: " + mob.deathEffect());
            deaths.add(mob.deathEffect());
            mob.discard();
        }
        if (deaths.size() != 2) test.fail("Missing intact or isolated variant");
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "death_modes")
    public static void isolatedLimbs(GameTestHelper test) {
        var origin = Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(11, 2, 11)));
        var kick = new Vector3f(0.04f, 0.25f, -0.11f);
        var intact = FragmentMotion.burst(origin, 0, kick, 93L, 10, 4, Injury.INTACT);
        if (intact.size() != 1 || FractureMesh.of(intact.get(0)).size() != 6
                || FractureMesh.of(intact.get(0)).stream().anyMatch(s -> !s.tissue().isEmpty()))
            test.fail("Intact death displayed wounds");
        var clear = new BloodStains();
        for (int t = 0; t < 40; t++) {
            intact.get(0).step(test.getLevel());
            intact.get(0).leaveStain(test.getLevel(), clear, t);
        }
        if (intact.get(0).fallProgress(1) != 1 || !clear.patches().isEmpty()) test.fail("Clean fall failed");
        var variants = java.util.EnumSet.noneOf(Injury.class);
        var critical = java.util.EnumSet.noneOf(Injury.class);
        for (int i = 0; i < 8; i++) {
            Injury injury = Injury.single(i, false);
            variants.add(injury);
            critical.add(Injury.single(i, true));
            var pieces = FragmentMotion.burst(origin, 25, kick, i, 10, 4, injury);
            var corpse = pieces.get(0);
            var limb = pieces.get(1);
            var body = FractureMesh.of(corpse);
            if (pieces.size() != 16 || corpse.part != Part.CORPSE || body.size() != 6
                    || limb.part != injury.limb || limb.slice.y() != injury.cut || limb.slice.h() != 12 - injury.cut)
                test.fail("Wrong isolated cut: " + injury);
            if (body.stream().filter(s -> !s.tissue().isEmpty()).count() != 1
                    || body.stream().anyMatch(s -> s.part() == injury.limb && s.tissue().isEmpty()))
                test.fail("Additional wound on intact body: " + injury);
            if (skinArea(corpse) + skinArea(limb) != skinArea(intact.get(0))) test.fail("Lost skin: " + injury);
            if (Math.abs(pieces.get(2).position.y - limb.position.y - limb.slice.h() / 32.0) > 0.001)
                test.fail("Particles emitted away from cut");
            var marks = new BloodStains();
            for (int t = 0; t < 75; t++) {
                corpse.step(test.getLevel());
                corpse.leaveStain(test.getLevel(), marks, t);
                limb.step(test.getLevel());
            }
            if (corpse.fallProgress(1) != 1 || marks.patches().isEmpty() || limb.position.y > origin.y + 0.2
                    || corpse.position.distanceTo(limb.position) < 0.4) test.fail("Bad landing: " + injury);
        }
        if (variants.size() != 8 || !critical.equals(java.util.EnumSet.of(Injury.LEFT_HAND, Injury.RIGHT_HAND,
                Injury.LEFT_FOOT, Injury.RIGHT_FOOT))) test.fail("Incorrect critical or normal variants");
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "overkill")
    public static void fragmentThreshold(GameTestHelper test) {
        var hit = test.getLevel().damageSources().generic();
        int x = 3;
        for (var type : ModEntities.TERRORISTS) {
            var mob = test.spawn(type.get(), x, 2, 5);
            mob.getAttribute(Attributes.ARMOR).setBaseValue(0);
            mob.hurt(hit, mob.getMaxHealth() + 1);
            if (!mob.isDeadOrDying() || mob.deathEffect() != DeathEffect.SHATTER) test.fail("Wrong overkill: " + mob.role);
            var exact = test.spawn(type.get(), x, 2, 10);
            exact.getAttribute(Attributes.ARMOR).setBaseValue(0);
            exact.hurt(hit, exact.getMaxHealth());
            if (!exact.isDeadOrDying() || !ordinary(exact)) test.fail("Equality must not scatter " + mob.role);
            x += 3;
        }
        var weak = test.spawn(ModEntities.TERRORIST.get(), 4, 2, 15);
        weak.setHealth(1);
        // minecraft:generic bypasses armour. Use a physical hit for this boundary.
        var attacker = test.spawn(EntityType.ZOMBIE, 4, 2, 17);
        weak.hurt(test.getLevel().damageSources().mobAttack(attacker), weak.getMaxHealth() + 0.5f);
        if (!weak.isDeadOrDying() || !ordinary(weak)) test.fail("Raw damage bypassed the armour threshold");
        var shielded = test.spawn(ModEntities.TERRORIST_ANTI_AIR.get(), 16, 2, 15);
        shielded.setAbsorptionAmount(5);
        shielded.hurt(hit, shielded.getMaxHealth() + 5);
        if (!shielded.isDeadOrDying() || !ordinary(shielded)) test.fail("Absorbed damage counted towards overkill");
        var buffed = test.spawn(ModEntities.TERRORIST_DRIVER.get(), 8, 2, 15);
        buffed.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60);
        buffed.setHealth(5);
        buffed.hurt(hit, 40);
        if (!buffed.isDeadOrDying() || !ordinary(buffed)) test.fail("Compared damage to remaining or default health");
        var saved = test.spawn(ModEntities.TERRORIST_SNIPER.get(), 12, 2, 15);
        saved.setItemSlot(EquipmentSlot.OFFHAND, Items.TOTEM_OF_UNDYING.getDefaultInstance());
        saved.hurt(hit, 100);
        if (!saved.isAlive() || saved.hasDeathEffect()) test.fail("Totem save created a corpse");
        saved.invulnerableTime = 0;
        saved.removeAllEffects();
        saved.setAbsorptionAmount(0);
        saved.hurt(hit, 8);
        if (!saved.isDeadOrDying() || !ordinary(saved)) test.fail("Previous overkill leaked into a later death");
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "fragments")
    public static void headshotDeath(GameTestHelper test) {
        var registry = test.getLevel().registryAccess();
        var shooter = test.spawn(EntityType.ZOMBIE, 3, 2, 3);
        var head = ModDamageTypes.causeGunFireHeadshotDamage(registry, shooter, shooter);
        var high = ModDamageTypes.causeGunFireHeadshotAbsoluteDamage(registry, shooter, shooter);
        int x = 4;
        for (var type : ModEntities.TERRORISTS) {
            var weak = test.spawn(type.get(), x, 2, 6);
            weak.setHealth(1);
            weak.hurt(head, 5);
            if (!weak.isDeadOrDying() || (weak.deathEffect() != DeathEffect.HEADSHOT_POOL
                    && weak.deathEffect() != DeathEffect.HEADSHOT_REAR))
                test.fail("Finishing headshot did not preserve the head: " + weak.role);
            var heavy = test.spawn(type.get(), x, 2, 10);
            heavy.hurt(high, 100);
            if (!heavy.isDeadOrDying() || !heavy.headShattered()) test.fail("Overkill replaced headshot: " + heavy.role);
            var survivor = test.spawn(type.get(), x, 2, 14);
            survivor.hurt(head, 3);
            if (!survivor.isAlive() || survivor.hasDeathEffect()) test.fail("Non-fatal shot broke the head");
            survivor.invulnerableTime = 0;
            survivor.hurt(test.getLevel().damageSources().generic(), survivor.getMaxHealth());
            if (!survivor.isDeadOrDying() || !ordinary(survivor)) test.fail("Earlier headshot carried over");
            x += 3;
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "fragments")
    public static void headshotFall(GameTestHelper test) {
        Vec3 origin = Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(11, 2, 11)));
        for (int sign : new int[]{1, -1}) {
            var pieces = FragmentMotion.burst(origin, 0, new Vector3f(0, 0.25f, sign * 0.12f), 93L, 1, 1, Injury.HEADSHOT);
            var body = pieces.get(0);
            var stains = new BloodStains();
            if (pieces.stream().anyMatch(p -> p.part.organ())) test.fail("Headshot opened torso");
            if (body.part != Part.CORPSE || FractureMesh.of(body).size() != 5
                    || FractureMesh.of(body).stream().anyMatch(s -> s.part() == Part.HEAD))
                test.fail("Expected one connected headless body");
            var head = pieces.stream().filter(p -> p.part == Part.HEAD).toList();
            if (head.size() != 8 || head.stream().map(p -> p.slice).distinct().count() != 8
                    || head.stream().mapToInt(TerroristGameTests::skinArea).sum() != 2 * 6 * 8 * 8)
                test.fail("Incorrect skull subdivision or lost skin texture");
            for (var p : pieces) {
                if (p.part.chip() && Math.abs(p.position.y - origin.y - 1.75) > 1e-5) test.fail("Wrong debris origin");
                if (FractureMesh.of(p).get(0).tissue().isEmpty()) test.fail("Missing cut surface");
            }
            for (int tick = 0; tick < 85; tick++) {
                for (var p : pieces) p.step(test.getLevel());
                body.leaveStain(test.getLevel(), stains, tick);
                if (tick == 4 && !(body.fallProgress(1) > 0 && body.fallProgress(1) < 1)) test.fail("Body snapped flat");
                if (body.position.y < origin.y + 0.13) test.fail("Corpse sank into floor");
            }
            if (body.fallProgress(1) != 1 || Math.abs(body.position.y - origin.y - 2.25/16) > 0.001
                    || (body.position.z - origin.z) * sign < 0.7 || body.position.distanceToSqr(body.previous) > 0.0001)
                test.fail("Body did not settle in impact direction: " + body.position.subtract(origin));
            if (stains.patches().stream().flatMap(p -> p.pixels.stream())
                    .noneMatch(pixel -> (pixel.z0() - origin.z) * sign > 1.3))
                test.fail("Missing pool under neck");
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "fragments")
    public static void headshotNearWall(GameTestHelper test) {
        Vec3 origin = Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(11, 2, 11)));
        test.setBlock(new BlockPos(11, 2, 12), Blocks.STONE);
        var corpse = FragmentMotion.burst(origin, 0, new Vector3f(0, 0.25f, 0.12f), 93L, 0, 0, Injury.HEADSHOT).get(0);
        for (int tick = 0; tick < 40; tick++) corpse.step(test.getLevel());
        if (corpse.position.z > origin.z - 0.7 || corpse.fallProgress(1) != 1)
            test.fail("Corpse fell through wall instead of toward clear floor");
        test.succeed();
    }

    private static int skinArea(FragmentMotion p) {
        return FractureMesh.of(p).stream().flatMap(s -> s.skin().stream()).mapToInt(f -> f.width() * f.height()).sum();
    }

    @GameTest(template = "dr_sbw_floor", batch = "fragments")
    public static void limbCuts(GameTestHelper test) {
        for (Part part : List.of(Part.RIGHT_ARM, Part.LEFT_ARM, Part.RIGHT_LEG, Part.LEFT_LEG)) {
            int splits = 0;
            for (long seed = 0; seed < 32; seed++) {
                var pieces = FragmentMotion.burst(Vec3.ZERO, 0, new Vector3f(0, 0.25f, 0), seed, 0, 0, Injury.SHATTER);
                var limb = pieces.stream().filter(p -> p.part == part).toList();
                if (limb.size() == 2) {
                    splits++;
                    if (limb.get(0).slice.h() != limb.get(1).slice.y()
                            || limb.get(0).slice.h() + limb.get(1).slice.h() != 12) test.fail("Mismatched limb cuts");
                } else if (limb.size() != 1) test.fail("Lost limb");
                if (limb.stream().mapToInt(TerroristGameTests::skinArea).sum() != 2 * (4 * 12 * 4 + 2 * 4 * 4))
                    test.fail("Bad sleeve or trouser coverage");
                for (var p : limb) {
                    var tissue = FractureMesh.of(p).get(0).tissue();
                    if (tissue.stream().noneMatch(f -> f.color() == 0xefd8b4)
                            || tissue.stream().noneMatch(f -> f.color() == 0x61101c)) test.fail("Missing bone or flesh");
                }
            }
            if (splits == 0 || splits == 32) test.fail("Limb never changes: " + part);
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "fragments")
    public static void torsoAndOrgans(GameTestHelper test) {
        var origin = Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(11, 2, 11)));
        int splits = 0;
        for (int seed = 0; seed < 32; seed++) {
            var pieces = FragmentMotion.burst(origin, 0, new Vector3f(0, 0.25f, 0), seed, 0, 0, Injury.SHATTER);
            var torso = pieces.stream().filter(p -> p.part == Part.BODY).toList();
            var organs = pieces.stream().filter(p -> p.part.organ()).toList();
            if (torso.stream().mapToInt(TerroristGameTests::skinArea).sum() != 2 * (2 * 12 * 12 + 2 * 8 * 4))
                test.fail("Incomplete jacket or chest UVs");
            if (torso.size() == 1) {
                if (!organs.isEmpty()) test.fail("Organs outside intact torso");
                continue;
            }
            if (torso.size() != 2 || torso.get(0).slice.h() != torso.get(1).slice.y()
                    || organs.size() != 3 || organs.stream().map(p -> p.part).distinct().count() != 3)
                test.fail("Missing cut or organ");
            if (++splits != 1) continue;
            var stains = new BloodStains();
            for (int tick = 1; tick < 90; tick++) {
                for (var p : pieces) {
                    p.step(test.getLevel());
                    p.leaveStain(test.getLevel(), stains, tick);
                }
                if (tick == 6 && torso.get(0).position.distanceTo(torso.get(1).position) < 0.7)
                    test.fail("Torso halves did not separate");
            }
            for (var p : organs) {
                if (p.position.y < origin.y || p.position.y > origin.y + 0.15
                        || p.previous.distanceToSqr(p.position) > 1e-5 || FractureMesh.of(p).get(0).tissue().isEmpty())
                    test.fail("Organ did not settle: " + p.part);
            }
            int cells = stains.patches().stream().mapToInt(p -> p.pixels.size()).sum();
            if (cells < 50 || cells > 240) test.fail("Unexpected stain coverage: " + cells);
        }
        if (splits == 0 || splits == 32) test.fail("Torso must vary by seed");
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "fragments")
    public static void bloodOnSlab(GameTestHelper test) {
        var local = new BlockPos(11, 3, 11);
        test.setBlock(local, Blocks.STONE_SLAB);
        var slab = test.absolutePos(local);
        var stains = new BloodStains();
        var point = Vec3.atCenterOf(slab).add(0.45, 0, 0.46);
        stains.splash(test.getLevel(), point, Part.CORPSE, 4);
        if (stains.patches().size() != 1) test.fail("Blood spilled into air at slab edge");
        var patch = stains.patches().iterator().next();
        if (patch.pixels.size() < 5 || patch.pixels.stream().anyMatch(p -> p.x1() > slab.getX() + 1
                || p.z1() > slab.getZ() + 1 || Math.abs(p.y() - point.y - 0.002) > 1e-6))
            test.fail("Bad stain clipping or height");
        if (patch.pixels.stream().map(p -> p.born()).distinct().count() < 2) test.fail("Pool did not spread");
        test.setBlock(local, Blocks.AIR);
        if (patch.visible(test.getLevel())) test.fail("Floating stain after removing support");
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "fragments")
    public static void fragmentPhysics(GameTestHelper test) {
        var level = test.getLevel();
        var floor = test.absolutePos(new BlockPos(11, 2, 11));
        var origin = Vec3.atBottomCenterOf(floor);
        var kick = new Vector3f(0.1f, 0.25f, -0.03f);
        var pieces = FragmentMotion.burst(origin, 25, kick, 93L, 30, 12, Injury.SHATTER);
        var limbs = pieces.stream().filter(p -> !p.part.chip()).toList();
        if (pieces.size() - limbs.size() != 42 || limbs.stream().filter(p -> !p.part.organ())
                .map(p -> p.part).distinct().count() != 6)
            test.fail("Incomplete body or incorrect debris count");
        var left = limbs.stream().filter(p -> p.part == Part.LEFT_ARM).findFirst().orElseThrow();
        var right = limbs.stream().filter(p -> p.part == Part.RIGHT_ARM).findFirst().orElseThrow();
        for (int tick = 0; tick < 110; tick++) {
            for (var piece : pieces) {
                if (tick >= piece.lifetime) continue;
                piece.step(level);
                if (!piece.rotation.isFinite() || !Double.isFinite(piece.position.lengthSqr())
                        || piece.position.y < floor.getY() - 0.015) test.fail("Invalid trajectory: " + piece.part);
            }
            if (tick == 5 && left.position.distanceTo(right.position) < 1)
                test.fail("Detached arms did not separate");
        }
        for (var limb : limbs) {
            if (limb.position.y > floor.getY() + 0.32 || limb.position.distanceToSqr(limb.previous) > 0.0001)
                test.fail("Fragment did not settle: " + limb.part + " " + limb.position);
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "rifleman", timeoutTicks = 150)
    public static void rifleman(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntities.TERRORIST.get();
        var mob = test.spawn(type, 6, 2, 10);
        var data = InfantryFireGameTests.rifle(mob);
        if (data == null || data.gunData() == null || data.gunData().ammo.get() <= 0
                || !"superbwarfare:ak_47".equals(String.valueOf(ForgeRegistries.ITEMS.getKey(mob.getMainHandItem().getItem()))))
            test.fail("Rifleman spawned without a loaded AK-47");
        int loaded = data.gunData().ammo.get();
        var player = targetPlayer(test, mob.position().add(8, 0, 0));
        test.runAfterDelay(90, () -> {
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            int remaining = data.gunData().ammo.get();
            if (remaining >= loaded || player.getHealth() >= player.getMaxHealth())
                test.fail("Rifleman did not damage the player at range, ammo=" + remaining);
            int reserve = MobGunState.INSTANCE.ammo(mob);
            CompoundTag saved = mob.saveWithoutId(new CompoundTag());
            mob.discard();
            var restored = type.create(level);
            restored.load(saved);
            level.addFreshEntity(restored);
            var restoredGun = MobGunData.from(restored).gunData();
            if (restoredGun == null || remaining != restoredGun.ammo.get() || reserve != MobGunState.INSTANCE.ammo(restored))
                test.fail("Loading the rifleman changed its ammo");
            long goals = restored.goalSelector.getAvailableGoals().stream().filter(g -> g.getGoal() instanceof GunShootGoal<?>).count();
            if (goals != 1) test.fail("Expected one SBW shooting goal after loading, got " + goals);
            restored.discard();
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "player_cover_fire", setupTicks = 10, timeoutTicks = 200)
    public static void peekAtPlayer(GameTestHelper test) {
        peek(test, false, CoverChange.NONE);
    }

    @GameTest(template = "dr_sbw_floor", batch = "player_cover_close", setupTicks = 10, timeoutTicks = 200)
    public static void closeDuringPeek(GameTestHelper test) {
        peek(test, true, CoverChange.NONE);
    }

    @GameTest(template = "dr_sbw_floor", batch = "player_cover_gone", setupTicks = 10, timeoutTicks = 200)
    public static void destroyedCover(GameTestHelper test) {
        peek(test, true, CoverChange.ON_SHOT);
    }

    @GameTest(template = "dr_sbw_floor", batch = "player_cover_after_return", setupTicks = 10, timeoutTicks = 200)
    public static void coverLostAfterReturn(GameTestHelper test) {
        peek(test, true, CoverChange.AFTER_RETURN);
    }

    @GameTest(template = "dr_sbw_floor", batch = "player_cover_before_peek", setupTicks = 10, timeoutTicks = 200)
    public static void coverLostBeforePeek(GameTestHelper test) {
        peek(test, true, CoverChange.BEFORE_PEEK);
    }

    @GameTest(template = "dr_sbw_floor", batch = "player_cover_approach", setupTicks = 10, timeoutTicks = 200)
    public static void coverLostOnApproach(GameTestHelper test) {
        peek(test, true, CoverChange.APPROACH);
    }

    private enum CoverChange { NONE, APPROACH, BEFORE_PEEK, ON_SHOT, AFTER_RETURN }

    private static void peek(GameTestHelper test, boolean auto, CoverChange change) {
        for (int x = 3; x <= 19; x++) for (int z = 2; z <= 29; z++) test.setBlock(x, 1, z, Blocks.STONE);
        for (int y = 2; y <= 4; y++) test.setBlock(11, y, 12, Blocks.OBSIDIAN);
        boolean approach = change == CoverChange.APPROACH;
        var soldier = test.spawn(ModEntities.TERRORIST.get(), approach ? 6 : 8, 2, 9);
        if (auto) soldier.addTag("dr_def_unit");
        var player = targetPlayer(test, Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(11, 2, auto ? 28 : 19))));
        var gun = InfantryFireGameTests.rifle(soldier).gunData();
        // Isolate cover timing from a reload during the longer approach at native RPM.
        // The regular 30-round magazine and reload are tested by InfantryFireGameTests.
        gun.propertyOverrideString.set("{\"Damage\":4,\"Magazine\":[60]}");
        gun.invalidateProperties();
        gun.ammo.set(gun.get(GunProp.MAGAZINE));
        if (!auto) gun.selectedFireMode.set(0);
        test.assertTrue(gun.selectedFireModeInfo().mode == (auto ? FireMode.AUTO : FireMode.SEMI), "Wrong fire mode");
        var movement = soldier.combat().movement;
        int interval = (int)Math.ceil(1200.0 / (gun.get(GunProp.RPM) * gun.get(GunProp.RPM_MULTIPLIER)));
        class Trial {
            int ticks, rounds, open, shot, cycles, released, burst, removed, resumed;
            boolean sheltered, irregular, restarted;
        }
        var trial = new Trial();
        trial.rounds = gun.ammo.get();
        test.onEachTick(() -> {
            trial.ticks++;
            Vec3 from = soldier.getEyePosition(), point = CombatSenses.aimPoint(player);
            boolean visible = CombatSenses.clear(soldier, from, point);
            boolean fired = gun.ammo.get() < trial.rounds;
            trial.rounds = gun.ammo.get();
            if (approach && trial.removed == 0 && soldier.getTarget() == player && visible
                    && movement.takingCover() && !movement.usingCover() && !soldier.getNavigation().isDone()) {
                // The reserved tile is still over two blocks away when the player closes in.
                player.setPos(player.position().add(0, 0, -6));
                test.assertTrue(soldier.distanceTo(player) <= 16, "Player did not enter close range");
                trial.removed = trial.ticks;
            }
            if (!approach && !trial.sheltered && soldier.getTarget() == player && movement.usingCover() && !visible) {
                trial.sheltered = true;
                // Cross 16 blocks while the rifleman is behind his own cover.
                if (auto) player.setPos(player.position().add(0, 0, -6));
                if (change == CoverChange.BEFORE_PEEK) trial.removed = trial.ticks;
            }
            if (trial.removed == 0 && trial.sheltered && movement.peeking() && visible
                    && !FireLanes.blocked(soldier, from, point, 0)) {
                if (trial.open == 0) trial.open = trial.ticks;
                if (fired && trial.shot == 0) {
                    trial.shot = trial.ticks;
                    if (change == CoverChange.ON_SHOT) trial.removed = trial.ticks;
                }
            }
            boolean back = trial.shot > 0 && !visible && !movement.peeking() && movement.usingCover();
            if (change == CoverChange.AFTER_RETURN && trial.removed == 0 && back
                    && soldier.blockPosition().equals(movement.cover())) trial.removed = trial.ticks;
            if (trial.removed > 0) {
                // Remove the pillar on approach, between peeks or during the burst.
                int elapsed = trial.ticks - trial.removed;
                if (elapsed == 0) for (int y = 2; y <= 4; y++) test.setBlock(11, y, 12, Blocks.AIR);
                if (!movement.takingCover() && trial.released == 0 && (!approach || soldier.getNavigation().isDone()))
                    trial.released = elapsed;
                if (approach && trial.released > 0 && !soldier.getNavigation().isDone()) trial.restarted = true;
                // An approach shot observed before removing the pillar is not a resumption.
                if (fired && (elapsed > 0 || change == CoverChange.ON_SHOT)) {
                    if (trial.resumed == 0) trial.resumed = trial.ticks;
                    trial.burst++;
                }
                if (trial.resumed > 0) trial.irregular |= fired != ((trial.ticks - trial.resumed) % interval == 0);
                if (elapsed < 28 && (trial.resumed == 0 || trial.ticks - trial.resumed < 5 * interval)) return;
                String result = "Player cover gone: when=" + change + " shot=" + trial.shot
                        + " removed=" + trial.removed + " resumed=" + trial.resumed + " releasedAfter=" + trial.released
                        + " burst=" + trial.burst + " irregular=" + trial.irregular + " slot=" + movement.cover()
                        + " restarted=" + trial.restarted;
                System.out.println(result);
                boolean sustained = trial.released > 0 && trial.released <= 8 && !trial.irregular && !trial.restarted
                        && trial.resumed - trial.removed <= (change == CoverChange.ON_SHOT ? 0 : 8)
                        && trial.burst == 6 && !movement.takingCover() && soldier.getNavigation().isDone();
                test.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
                soldier.discard();
                test.assertTrue(sustained, result);
                test.succeed();
                return;
            }
            if ((!back || change != CoverChange.NONE) && trial.ticks < 175) return;
            String timing = "Player peek: mode=" + gun.selectedFireModeInfo().mode + " cycle=" + (++trial.cycles)
                    + " sheltered=" + trial.sheltered + " open=" + trial.open
                    + " shot=" + trial.shot + " back=" + (back ? trial.ticks : 0);
            System.out.println(timing);
            boolean ok = change == CoverChange.NONE && back && soldier.distanceTo(player) <= 16 && trial.open > 0
                    && trial.shot - trial.open <= 3 && trial.ticks - trial.shot <= 28;
            if (auto && ok && trial.cycles == 1) {
                // The next peek starts inside 16 blocks, with mission pursuit still enabled.
                trial.open = trial.shot = 0;
                return;
            }
            String detail = timing + " pos=" + soldier.position() + " slot=" + movement.cover()
                    + " target=" + soldier.getTarget();
            test.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            soldier.discard();
            test.assertTrue(ok, detail);
            test.succeed();
        });
    }

    private static ServerPlayer targetPlayer(GameTestHelper test, Vec3 pos) {
        var level = test.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "RiflemanTest"));
        new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        player.setHealth(200);
        player.setPos(pos);
        level.addNewPlayer(player);
        // A fresh ServerPlayer has 60 ticks of spawn protection. Simulate an existing player.
        for (int tick = 0; tick < 60; tick++) player.tick();
        return player;
    }

    @GameTest(template = "dr_sbw_floor", batch = "armored_patrol", timeoutTicks = 205)
    public static void armoredPatrol(GameTestHelper test) {
        checkPatrol(test, "ba10", ModEntities.BA10.get());
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_patrol", timeoutTicks = 205)
    public static void tankPatrol(GameTestHelper test) {
        checkPatrol(test, "t55a", ModEntities.T55A.get());
    }

    private static void discardGunner(VehicleEntity car) {
        if (car.getNthEntity(1) instanceof TerroristEntity gunner) gunner.discard();
    }

    private static void checkPatrol(GameTestHelper test, String id, EntityType<? extends VehicleEntity> type) {
        var level = test.getLevel();
        ServerPlayer[] practiceTarget = new ServerPlayer[1];
        test.onEachTick(() -> {
            // Keep recording real hits while the tracked drivetrain spins up.
            var player = practiceTarget[0];
            if (player != null && player.isAlive() && player.getHealth() < 500) player.setHealth(900);
        });
        var pos = test.absolutePos(new BlockPos(11, 3, 4));
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPosition(pos.getCenter());
        level.getServer().getCommands().performPrefixedCommand(source, "function dragonrise_reforge:spawn/" + id + "_patrol");
        test.runAfterDelay(32, () -> {
            var cars = level.getEntitiesOfClass(VehicleEntity.class, new AABB(pos).inflate(4), v -> v.getType() == type);
            if (cars.size() != 1 || !(cars.get(0).getActiveDriver() instanceof TerroristEntity))
                test.fail("Patrol function did not create a crewed " + id);
            var car = cars.get(0);
            var driver = (TerroristEntity) car.getActiveDriver();
            if (driver.role != TerroristEntity.Role.DRIVER || car.getSeatIndex(driver) != 0
                    || !driver.hiddenInVehicle() || driver.canUseHands())
                test.fail("Wrong crew or an exposed driver in " + id);
            var rifle = MobGunData.from(driver).gunData();
            int rounds = rifle.ammo.get();
            int ammo = car.getAmmoCount("MachineGun");
            if (ammo <= 0 || car.getEnergy() <= 0) test.fail("Patrol spawned without supplies, ammo=" + ammo);
            var start = car.position();
            var forward = car.getForwardDirection();
            // Keep the victim inside the 22-block floor rather than inside the outer test barrier.
            var player = targetPlayer(test, start.add(16.5 * forward.x + 2, 0, 16.5 * forward.z));
            if (type == ModEntities.T55A.get()) {
                // Two live machine guns can otherwise kill the dummy before the hull starts moving.
                player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                player.setHealth(1000);
                practiceTarget[0] = player;
            }
            test.runAfterDelay(120, () -> {
                practiceTarget[0] = null;
                level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
                var delta = car.position().subtract(start);
                double moved = delta.x * forward.x + delta.z * forward.z;
                if (moved < 0.25 || moved > 10 || car.getAmmoCount("MachineGun") >= ammo || rifle.ammo.get() != rounds
                        || (type == ModEntities.T55A.get() && car.getAmmoCount("Cannon") != 1)
                        || player.getHealth() >= player.getMaxHealth())
                    test.fail(id + " travel=" + moved + ", MG=" + car.getAmmoCount("MachineGun")
                            + "/" + ammo + ", sidearm=" + rifle.ammo.get() + ", player health=" + player.getHealth()
                            + ", cannon=" + car.getAmmoCount("Cannon")
                            + ", target=" + car.aiTurretTarget("main") + ", aiming=" + car.weaponNameForTurret("main")
                            + ", muzzle=" + car.getShootPos(driver, 1f) + ", direction=" + car.getShootDirectionForHud(driver, 1f)
                            + ", player=" + player.getBoundingBox().getCenter() + ", canShoot=" + car.canShoot(driver));
                driver.stopRiding();
                if (driver.hiddenInVehicle() || !driver.canUseHands()) test.fail("Driver still hidden on foot");
                if (car.forwardInputDown() || car.upInputDown() || car.aiTurretTarget("main") != null)
                    test.fail("Stale driver controls");
                driver.discard();
                discardGunner(car);
                car.discard();
                test.succeed();
            });
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_boarding", timeoutTicks = 115)
    public static void tankBoarding(GameTestHelper test) {
        var tank = test.spawn(ModEntities.T55A.get(), 11, 3, 11);
        var other = test.spawn(ModEntities.ZTZ59A.get(), 18, 3, 11);
        tank.setEnergy(tank.getMaxEnergy());
        other.setEnergy(other.getMaxEnergy());
        other.addTag("dr_patrol");
        tank.setLocked(true);
        var driver = test.spawn(ModEntities.TERRORIST_DRIVER.get(), 14, 3, 11);
        test.runAfterDelay(27, () -> {
            if (driver.isPassenger() || ArmoredCarGoal.supports(other))
                test.fail("Driver claimed a locked tank or an unsupported patrol vehicle");
            tank.setLocked(false);
            tank.addTag("dr_patrol");
        });
        test.runAfterDelay(94, () -> {
            if (tank.getActiveDriver() != driver || !driver.hiddenInVehicle() || tank.getSeatIndex(driver) != 0)
                test.fail("Driver failed to board the assigned T-55A");
            if (!(tank.getNthEntity(1) instanceof TerroristEntity gunner) || gunner.canUseHands())
                test.fail("Missing crew on assigned patrol tank");
            discardGunner(tank);
            tank.assignCrew(driver);
            if (tank.getNthEntity(1) != null) test.fail("Gunner respawned after removal");
            driver.discard();
            tank.discard();
            other.discard();
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_cannon", timeoutTicks = 175)
    public static void tankCannon(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(11, 3, 4));
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPosition(pos.getCenter());
        level.getServer().getCommands().performPrefixedCommand(source, "function dragonrise_reforge:spawn/t55a_patrol");
        var tank = level.getEntitiesOfClass(ZTZ59AEntity.class, new AABB(pos).inflate(4),
                v -> v.getType() == ModEntities.T55A.get()).get(0);
        var target = test.spawn(ModEntities.BA10.get(), 11, 3, 20);
        var player = targetPlayer(test, target.position());
        if (!target.boardSeat(player, 0)) test.fail("Could not board the target car");
        if (tank.getAmmoCount("Cannon") != 1 || !tank.getGunData("Cannon").hasBackupAmmo(tank))
            test.fail("Missing tank ammunition");
        test.onEachTick(() -> {
            if (tank.getAmmoCount("Cannon") != 0) return;
            if (tank.getWeaponIndex(0) != 0 || tank.getGunData("Cannon").selectedAmmoType.get() != 0
                    || !player.getStringUUID().equals(tank.aiTurretTarget("main")))
                test.fail("Tank fired without tracking the occupied car");
            player.stopRiding();
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            tank.getActiveDriver().discard();
            discardGunner(tank);
            target.discard();
            tank.discard();
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_switch_ap", timeoutTicks = 285)
    public static void tankSwitchAP(GameTestHelper test) {
        checkSwitchAP(test, "t55a", ModEntities.T55A.get());
    }

    // Let the next arena's entity sections become active before the command and immediate lookup.
    @GameTest(template = "dr_sbw_floor", batch = "car_switch_ap", setupTicks = 10, timeoutTicks = 285)
    public static void carSwitchAP(GameTestHelper test) {
        checkSwitchAP(test, "ba10", ModEntities.BA10.get());
    }

    private static void checkSwitchAP(GameTestHelper test, String id, EntityType<? extends VehicleEntity> type) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(11, 3, 4));
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPosition(pos.getCenter());
        level.getServer().getCommands().performPrefixedCommand(source, "function dragonrise_reforge:spawn/" + id + "_patrol");
        var cars = level.getEntitiesOfClass(VehicleEntity.class, new AABB(pos).inflate(4), v -> v.getType() == type);
        test.assertTrue(cars.size() == 1, "Expected one " + id + " at " + pos + ", found " + cars.size());
        var car = cars.get(0);
        var target = test.spawn(ModEntities.BA10.get(), 11, 3, 20);
        car.modifyGunData("Cannon", gun -> {
            gun.changeAmmoConsumer(1, car);
            gun.reloadAmmo(car, false);
        });
        var gun = car.getGunData("Cannon");
        if (gun.selectedAmmoType.get() != 1 || gun.ammo.get() != 1) test.fail("Could not preload HE");
        var player = targetPlayer(test, target.position());
        if (!target.boardSeat(player, 0)) test.fail("Could not board target vehicle");
        test.runAfterDelay(255, () -> test.fail(id + " missed occupied vehicle: type=" + gun.selectedAmmoType.get()
                + ", loaded=" + gun.ammo.get() + ", reserve=" + gun.countBackupAmmo(car)
                + ", target=" + car.aiTurretTarget("main") + ", hit=" + armorHits.get(car.getUUID())));
        test.onEachTick(() -> {
            if (!target.getUUID().equals(armorHits.get(car.getUUID()))) return;
            armorHits.remove(car.getUUID());
            player.stopRiding();
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            car.getActiveDriver().discard();
            discardGunner(car);
            target.discard();
            car.discard();
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "patrol_movement", timeoutTicks = 130)
    public static void patrolMovement(GameTestHelper test) {
        var tank = test.spawn(ModEntities.T55A.get(), 11, 3, 11);
        tank.setEnergy(tank.getMaxEnergy());
        var driver = test.spawn(ModEntities.TERRORIST_DRIVER.get(), 14, 3, 11);
        if (!tank.boardSeat(driver, 0)) test.fail("Driver could not enter tank");
        test.runAfterDelay(30, () -> {
            // Issue the movement orders on the same physics step as the controlled turret angles.
            // The live patrol tests separately check autonomous tracking, movement, and hits.
            var victim = targetPlayer(test, tank.position().add(0, 0, 7));
            var control = new ArmoredCarGoal(driver);
            try {
                driver.setTarget(victim);
                control.tick();
                test.assertTrue(tank.forwardInputDown() && !tank.backInputDown(), "No forward ram");
                victim.setPos(tank.position().add(0, 0, -7));
                driver.combat().senses.tick();
                control.tick();
                test.assertTrue(driver.getTarget() == null && tank.aiTurretTarget("main") == null
                        && !tank.backInputDown(), "Driver saw a target in the blind rear sector");
                tank.setTurretYaw(0, 180);
                driver.setTarget(victim);
                control.tick();
                test.assertTrue(tank.backInputDown() && !tank.forwardInputDown(), "No reverse ram");
                tank.setTurretYaw(0, 90);
                victim.setPos(tank.position().add(6, 0, -2));
                control.tick();
                test.assertTrue(tank.forwardInputDown(), "No retreat from rear flank");
                victim.setPos(tank.position().add(6, 0, 2));
                control.tick();
                test.assertTrue(tank.forwardInputDown(), "Driver oscillated instead of pulling clear");
                tank.setTurretYaw(0, 0);
                victim.setPos(tank.position().add(0, 0, 14));
                control.tick();
                victim.setPos(tank.position().add(6, 0, 4));
                control.tick();
                test.assertTrue(tank.backInputDown(), "No retreat from front flank");
                driver.stopRiding();
                test.assertTrue(!tank.backInputDown() && !tank.forwardInputDown(), "Driver left controls engaged");
            } finally {
                test.getLevel().removePlayerImmediately(victim, Entity.RemovalReason.DISCARDED);
                driver.discard();
                tank.discard();
            }
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "tank_cover", timeoutTicks = 305)
    public static void tankCover(GameTestHelper test) {
        checkCover(test, "t55a", ModEntities.T55A.get());
    }

    @GameTest(template = "dr_sbw_floor", batch = "car_cover", timeoutTicks = 305)
    public static void carCover(GameTestHelper test) {
        checkCover(test, "ba10", ModEntities.BA10.get());
    }

    private static void checkCover(GameTestHelper test, String id, EntityType<? extends VehicleEntity> type) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(11, 3, 4));
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPosition(pos.getCenter());
        level.getServer().getCommands().performPrefixedCommand(source, "function dragonrise_reforge:spawn/" + id + "_patrol");
        var car = level.getEntitiesOfClass(VehicleEntity.class, new AABB(pos).inflate(4), v -> v.getType() == type).get(0);
        ServerPlayer[] victim = new ServerPlayer[1];
        test.runAfterDelay(30, () -> {
            victim[0] = targetPlayer(test, car.position().add(0, 0, 16.5));
            ((TerroristEntity) car.getActiveDriver()).setTarget(victim[0]);
        });
        test.runAfterDelay(36, () -> {
            if (!victim[0].getStringUUID().equals(car.aiTurretTarget("main"))) test.fail(id + " never spotted player");
            for (int x = 7; x <= 16; x++) for (int y = 2; y <= 7; y++) test.setBlock(x, y, 19, Blocks.OBSIDIAN);
        });
        int[] initial = {-1};
        test.runAfterDelay(42, () -> {
            if (car.aiTurretTarget("main") != null) test.fail("Still tracking player through wall");
            initial[0] = car.getAmmoCount("MachineGun");
            victim[0].setPos(victim[0].position().add(4, 0, 0));
        });
        test.runAfterDelay(85, () -> {
            if (initial[0] - car.getAmmoCount("MachineGun") < 2) test.fail(id + " did not suppress cover");
        });
        test.runAfterDelay(276, () -> {
            var gun = car.getGunData("Cannon");
            test.fail(id + " did not fire HE: type=" + gun.selectedAmmoType.get() + " loaded=" + gun.ammo.get()
                    + " backup=" + gun.countBackupAmmo(car) + " reloading=" + gun.reloading()
                    + " MG=" + car.getAmmoCount("MachineGun") + ", pos=" + car.position());
        });
        test.onEachTick(() -> {
            if (initial[0] < 0) return;
            var hit = shellHits.remove(car.getUUID());
            if (hit == null) return;
            try {
                if (car.getGunData("Cannon").selectedAmmoType.get() != 1 || car.aiTurretTarget("main") != null
                        || initial[0] - car.getAmmoCount("MachineGun") < 2)
                    test.fail(id + " fired the wrong round or tracked the hidden player");
                var wall = test.absolutePos(new BlockPos(11, 3, 19));
                if (Math.abs(hit.getX() - wall.getX()) > 1 || hit.getZ() != wall.getZ() || Math.abs(hit.getY() - wall.getY()) > 2)
                    test.fail(id + " missed original cover: hit " + hit + " expected " + wall);
                test.succeed();
            } finally {
                level.removePlayerImmediately(victim[0], Entity.RemovalReason.DISCARDED);
                if (car.getActiveDriver() != null) car.getActiveDriver().discard();
                discardGunner(car);
                car.discard();
            }
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "rifleman")
    public static void structureSpawns(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(8, 2, 8));
        var chunk = level.getChunkAt(pos);
        var starts = new HashMap<>(chunk.getAllStarts());
        var refs = new HashMap<>(chunk.getAllReferences());
        var type = ModEntities.TERRORIST.get();
        if (SpawnPlacements.getPlacementType(type) != SpawnPlacements.Type.ON_GROUND)
            test.fail("Rifleman needs a solid floor");
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        // Insert a temporary piece at this test position; GameTest worlds don't generate landmarks.
        var piece = new DesertPyramidPiece(level.random, pos.getX(), pos.getZ());
        piece.move(0, pos.getY() - piece.getBoundingBox().minY(), 0);
        for (var key : List.of(BuiltinStructures.PILLAGER_OUTPOST, BuiltinStructures.DESERT_PYRAMID, BuiltinStructures.IGLOO)) {
            var structure = registry.getOrThrow(key);
            var vanilla = key == BuiltinStructures.PILLAGER_OUTPOST
                    ? WeightedRandomList.create(new SpawnerData(EntityType.PILLAGER, 1, 1, 1))
                    : WeightedRandomList.create(new SpawnerData(EntityType.ZOMBIE, 95, 4, 4),
                            new SpawnerData(EntityType.SKELETON, 100, 4, 4));
            try {
                chunk.setStartForStructure(structure, new StructureStart(structure, chunk.getPos(), 0, new PiecesContainer(List.of(piece))));
                chunk.addReferenceForStructure(structure, chunk.getPos().toLong());
                var entries = ForgeEventFactory.getPotentialSpawns(level, MobCategory.MONSTER, pos, vanilla).unwrap();
                boolean present = entries.stream().anyMatch(entry -> ModEntities.TERRORISTS.stream()
                        .anyMatch(role -> role.get() == entry.type));
                if (present != (key != BuiltinStructures.IGLOO) || !entries.containsAll(vanilla.unwrap()))
                    test.fail("Wrong monster pool at " + key.location());
                if (key == BuiltinStructures.DESERT_PYRAMID && entries.size() != vanilla.unwrap().size() + 4)
                    test.fail("Missing specialist spawn entries");
                if (!ForgeEventFactory.getPotentialSpawns(level, MobCategory.MONSTER, pos, vanilla).unwrap().containsAll(entries))
                    test.fail("Spawn list failed vanilla's second membership check");
            } finally {
                chunk.setAllStarts(starts);
                chunk.setAllReferences(refs);
            }
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "specialists", timeoutTicks = 420)
    public static void sniperLoadouts(GameTestHelper test) {
        var level = test.getLevel();
        var sniper = test.spawn(ModEntities.TERRORIST_SNIPER.get(), 4, 2, 10);
        var loadout = MobGunData.from(sniper);
        var guns = loadout.data.guns.list;
        if (guns.size() != 2 || !"superbwarfare:mosin_nagant".equals(guns.get(0).value.id)
                || !"superbwarfare:svd".equals(guns.get(1).value.id)
                || guns.get(0).value.weight != 9 || guns.get(1).value.weight != 1)
            test.fail("Expected 90% Mosin, 10% SVD");
        var player = targetPlayer(test, sniper.position().add(15, 0, 0));
        // A dispersed opening round can legitimately miss. Require a real ammo debit AND a hit
        // from each loadout, with room for follow-up shots after cycling the Mosin's bolt.
        int[] index = {0}, elapsed = {0}, magazine = {0};
        test.onEachTick(() -> {
            var gun = guns.get(index[0]).value;
            if (elapsed[0]++ == 0) {
                loadout.equipNew(new MobGunData.Selection(index[0], gun.key, gun));
                magazine[0] = loadout.gunData().ammo.get();
                if (magazine[0] < 1) test.fail("Unloaded " + gun.id);
                return;
            }
            boolean hit = loadout.gunData().ammo.get() < magazine[0] && player.getHealth() < player.getMaxHealth();
            if (!hit && elapsed[0] < 200) return;
            if (hit && index[0] == 0) {
                index[0]++;
                elapsed[0] = 0;
                player.setHealth(player.getMaxHealth());
                return;
            }
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            sniper.discard();
            if (!hit) test.fail("Failed to fire and hit the test player with " + gun.id);
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "patrol_boarding", timeoutTicks = 100)
    public static void patrolBoarding(GameTestHelper test) {
        var car = test.spawn(ModEntities.BA10.get(), 11, 3, 11);
        car.setEnergy(car.getMaxEnergy());
        var driver = test.spawn(ModEntities.TERRORIST_DRIVER.get(), 14, 3, 11);
        var open = test.spawn(ModEntities.FAVA.get(), 4, 3, 4);
        car.setLocked(true);
        var passenger = test.spawn(ModEntities.TERRORIST.get(), 5, 3, 4);
        if (!open.boardSeat(passenger, 0) || passenger.hiddenInVehicle() || passenger.canUseHands())
            test.fail("Exposed seat should show its occupant without the handheld weapon");
        test.runAfterDelay(24, () -> {
            if (driver.isPassenger()) test.fail("Driver took a locked car");
            car.setLocked(false);
            car.addTag("dr_patrol");
        });
        test.runAfterDelay(78, () -> {
            if (car.getActiveDriver() != driver || !driver.hiddenInVehicle()) test.fail("Failed to board assigned BA-10");
            driver.discard();
            car.discard();
            passenger.discard();
            open.discard();
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "anti_tank", timeoutTicks = 130)
    public static void antiTank(GameTestHelper test) {
        var level = test.getLevel();
        var gunner = test.spawn(ModEntities.TERRORIST_ANTI_TANK.get(), 3, 2, 10);
        var gun = MobGunData.from(gunner).gunData();
        if (gun == null || gun.selectedAmmoType.get() != 1 || gun.ammo.get() != 1)
            test.fail("RPG must have a standard anti-tank rocket loaded");
        var car = test.spawn(ModEntities.BA10.get(), 19, 3, 10);
        var player = targetPlayer(test, gunner.position().add(13, 0, 0));
        if (!gunner.canAttack(player) || LauncherAttackGoal.targetFor(gunner, player) != null) test.fail("RPG targeted infantry");
        if (!car.boardSeat(player, 0) || !gunner.canAttack(player)) test.fail("RPG ignored an occupied car");
        test.onEachTick(() -> {
            for (var rocket : level.getEntitiesOfClass(RpgRocketStandardEntity.class, gunner.getBoundingBox().inflate(28))) {
                if (rocket.getOwner() != gunner) continue;
                rocket.discard();
                player.stopRiding();
                level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
                gunner.discard();
                car.discard();
                test.succeed();
                return;
            }
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "anti_air", timeoutTicks = 135)
    public static void antiAir(GameTestHelper test) {
        var level = test.getLevel();
        // The test floor may be below terrain. Put the flight path above both terrain and barriers.
        var origin = test.absolutePos(BlockPos.ZERO);
        int sky = 120 - origin.getY();
        for (int x = 0; x <= 24; x++) {
            var p = test.absolutePos(new BlockPos(x, 0, 10));
            sky = Math.max(sky, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                    p.getX(), p.getZ()) + 12 - origin.getY());
        }
        var gunner = test.spawn(ModEntities.TERRORIST_ANTI_AIR.get(), 3, sky, 10);
        gunner.setNoGravity(true);
        var player = targetPlayer(test, gunner.position().add(15, 0, 0));
        if (!gunner.canAttack(player) || LauncherAttackGoal.targetFor(gunner, player) != null) test.fail("Igla targeted infantry");
        var aircraft = test.spawn(ModEntities.AH1F.get(), 19, sky + 60, 10);
        // Start in powered hover so the empty test controls can't crash the aircraft during lock-on.
        aircraft.setEnergy(aircraft.getMaxEnergy());
        aircraft.setEngineStart(true);
        aircraft.setEngineStartOver(true);
        aircraft.setHoverMode(true);
        aircraft.setPower(0.12f);
        aircraft.setSynchedPropellerRot(0.12f);
        if (!aircraft.boardSeat(player, 0) || !gunner.canAttack(player)) test.fail("Igla ignored an occupied helicopter");
        test.runAfterDelay(90, () -> {
            var gun = MobGunData.from(gunner).gunData();
            test.fail("Missing Igla launch: ammo=" + gun.ammo.get() + ", target=" + gunner.getTarget()
                    + ", pilot=" + player.getVehicle() + ", airborne=" + !aircraft.onGround()
                    + ", sight=" + gunner.hasLineOfSight(aircraft) + ", distance=" + gunner.distanceTo(aircraft));
        });
        test.onEachTick(() -> {
            for (var missile : level.getEntitiesOfClass(IglaMissileEntity.class, gunner.getBoundingBox().inflate(90))) {
                if (missile.getOwner() != gunner) continue;
                if (!aircraft.getStringUUID().equals(missile.getTargetUUID())) test.fail("Igla did not lock the aircraft");
                missile.discard();
                player.stopRiding();
                level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
                gunner.discard();
                aircraft.discard();
                test.succeed();
                return;
            }
        });
    }
}
