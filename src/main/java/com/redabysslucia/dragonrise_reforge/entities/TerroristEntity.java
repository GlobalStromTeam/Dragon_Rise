package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.mob_guns.MobGunState;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.events.DefenderAdvancement;
import com.redabysslucia.dragonrise_reforge.raid.VillageRaids;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.NotNull;

public class TerroristEntity extends Monster implements ArmedNpc {
    // Kind is sent as an ordinal. Preserve the IDs already on the wire.
    public enum DeathEffect { NONE, HIDDEN, FALL, SINGLE, CRITICAL, HEADSHOT, SHATTER, HEADSHOT_POOL, HEADSHOT_REAR }
    private static final EntityDataAccessor<CompoundTag> DEATH_DATA =
            SynchedEntityData.defineId(TerroristEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private final CombatantState combat;
    private float spreadMultiplier = 1;
    private float damageMultiplier = 1;
    private boolean avoidAircraft = true;
    final TerroristWeapons weapons = new TerroristWeapons(this);

    float spreadMultiplier() { return spreadMultiplier; }
    float damageMultiplier() { return damageMultiplier; }
    boolean avoidsAircraft() { return avoidAircraft; }

    private static float multiplier(CompoundTag tag, String key, int max) {
        if (!tag.contains(key, Tag.TAG_ANY_NUMERIC)) return 1;
        double value = tag.getDouble(key);
        return Double.isFinite(value) ? (float)Math.max(0, Math.min(max, value)) : 1;
    }

    @Override public void addAdditionalSaveData(@NotNull CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("DrSpreadMultiplier", spreadMultiplier);
        tag.putFloat("DrDamageMultiplier", damageMultiplier);
        tag.putBoolean("DrAvoidAircraft", avoidAircraft);
        weapons.save(tag);
    }

    @Override public void readAdditionalSaveData(@NotNull CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        spreadMultiplier = multiplier(tag, "DrSpreadMultiplier", 10);
        damageMultiplier = multiplier(tag, "DrDamageMultiplier", 100);
        boolean avoid = !tag.contains("DrAvoidAircraft", Tag.TAG_ANY_NUMERIC) || tag.getBoolean("DrAvoidAircraft");
        if (avoidAircraft != avoid) {
            avoidAircraft = avoid;
            if (disperse != null) disperse.resetThreat();
            if (shelter != null) shelter.reset();
        }
        weapons.load(tag);
    }

    final DisperseGoal disperse;
    final TankShelter shelter;
    RaidPursuit pursuit;

    public enum Role {
        RIFLEMAN("terrorist", "rifleman"),
        SNIPER("terrorist_sniper", "sniper"),
        ANTI_TANK("terrorist_anti_tank", "anti_tank"),
        ANTI_AIR("terrorist_anti_air", "anti_air"),
        DRIVER("terrorist_driver", "driver"),
        PILOT("terrorist_pilot", "driver"),
        BOMBER("terrorist_bomber", "bomber");

        public final String id;
        public final ResourceLocation skin;

        Role(String id, String skin) {
            this.id = id;
            this.skin = new ResourceLocation(Dragonrise_reforge.MODID, "textures/entity/terrorist/" + skin + ".png");
        }

        boolean launcher() {
            return this == ANTI_TANK || this == ANTI_AIR;
        }
    }

    public final Role role;

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DEATH_DATA, new CompoundTag());
    }

    @Override
    public CombatantState combat() { return combat; }

    @Override
    protected @NotNull PathNavigation createNavigation(@NotNull Level level) {
        return new GroundPathNavigation(this, level) {
            @Override
            protected @NotNull PathFinder createPathFinder(int maxNodes) {
                nodeEvaluator = new WalkNodeEvaluator() {
                    @Override
                    public void prepare(@NotNull PathNavigationRegion region, @NotNull Mob mob) {
                        super.prepare(region, mob);
                        // Vanilla floors height + 1. A 2.0-block soldier fits under a standard
                        // lintel, but that formula asks for three blocks of clearance.
                        if (canOpenDoors()) entityHeight = (int) Math.ceil(mob.getBbHeight());
                    }
                };
                nodeEvaluator.setCanPassDoors(true);
                return new PathFinder(nodeEvaluator, maxNodes);
            }

            @Override
            public void stop() {
                super.stop();
                // Removing several cover blocks queues a second path update. Vanilla
                // stop() clears the path but leaves that update pointing at the old tile.
                hasDelayedRecomputation = false;
            }
        };
    }

    @Override
    public boolean hurt(@NotNull DamageSource source, float amount) {
        return combat.hurt(source, amount, super::hurt);
    }

    @Override
    public void die(@NotNull DamageSource source) {
        boolean firstDeath = !level().isClientSide && !dead;
        boolean enclosed = firstDeath && hiddenInVehicle();
        super.die(source);
        if (!firstDeath || !dead || hasDeathEffect()) return;
        if (!BattleOrders.tagged(this, "dr_mission") && source.getEntity() instanceof ServerPlayer player) DefenderAdvancement.check(player);
        var killer = CombatSenses.sourceOf(source.getEntity());
        VillageRaids.killed(this, killer == null ? CombatSenses.sourceOf(source.getDirectEntity()) : killer);
        combat.died(source, enclosed);
    }

    @Override
    public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key == DEATH_DATA) combat.synced();
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == 60 && hasDeathEffect()) return;
        super.handleEntityEvent(event);
    }

    public TerroristEntity(EntityType<TerroristEntity> type, Level level, Role role) {
        super(type, level);
        this.role = role;
        combat = new CombatantState(this, role.skin, DEATH_DATA);
        disperse = role == Role.ANTI_AIR || role == Role.PILOT || role == Role.BOMBER ? null : new DisperseGoal(this);
        shelter = role == Role.DRIVER ? new TankShelter() : null;
        xpReward = 40;
        if (level.isClientSide) return;
        ((GroundPathNavigation) getNavigation()).setCanOpenDoors(true);
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        if (role == Role.BOMBER) {
            goalSelector.addGoal(0, new IedChargeGoal(this));
        } else {
            registerCombatGoals();
            if (disperse != null) goalSelector.addGoal(-2, disperse);
            targetSelector.addGoal(0, combat.senses);
            goalSelector.addGoal(1, combat.escort);
            goalSelector.addGoal(2, new RaidAdvanceGoal(this));
            if (role == Role.DRIVER) {
                goalSelector.addGoal(-1, new BoardPatrolCarGoal(this));
                goalSelector.addGoal(-1, new GroundDriverGoal(this));
            }
            if (role == Role.PILOT) goalSelector.addGoal(-1, new PilotGoal(this));
            goalSelector.addGoal(0, role.launcher() ? new LauncherAttackGoal(this) : new InfantryCombatGoal(this));
        }
    }

    @Override
    public boolean canAttack(@NotNull LivingEntity target) {
        if (role == Role.BOMBER && !IedChargeGoal.canPursue(target)) return false;
        if (disperse != null && AirThreat.airborne(target)) return false;
        if (!BattleOrders.opponent(this, target, !(target instanceof TerroristEntity)) || !super.canAttack(target)) return false;
        // Only a crewed stationary ZU-23 can engage ground contacts. A dismounted
        // anti-air soldier retains the original handheld launcher restrictions.
        if (getVehicle() instanceof ZU23Entity gun && gun.operatedBy(this)
                && !target.isPassenger() && !target.isFallFlying()) {
            return target instanceof Player || target instanceof ArmedNpc
                    || target instanceof CivilianEntity || VillageRaids.attacksResident(this, target);
        }
        return !role.launcher() || LauncherAttackGoal.onFoot(target)
                || (target instanceof PeacekeeperEntity && !target.isPassenger())
                || LauncherAttackGoal.targetFor(this, target) != null && (isPassenger() || weapons.launcherAvailable());
    }

    @Override
    public boolean isAlliedTo(@NotNull Entity other) {
        if (isPassenger() || other.isPassenger()) {
            var own = BattleOrders.team(this);
            var theirs = BattleOrders.team(other);
            if (own != null && theirs != null) return own.isAlliedTo(theirs);
        }
        return super.isAlliedTo(other);
    }

    @Override
    public void onAddedToWorld() {
        super.onAddedToWorld();
        // SBW has already restored saved loadouts (including empty magazines) on EntityJoinLevelEvent.
        if (role == Role.BOMBER || level().isClientSide || MobGunState.INSTANCE.selectionKey(this) != null) return;

        // Migrate old bow placeholders and equip the role even when random guns for ordinary mobs are off.
        if (getMainHandItem().is(Items.BOW)) setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        combat.equip();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (role == Role.BOMBER) return;
        if (role == Role.PILOT && AirRaid.orphan(this)) {
            discard();
            return;
        }
        if (disperse == null || !disperse.active()) BattleOrders.move(this);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
    }

    // Mob calls registerGoals before the role is assigned.
    private void registerCombatGoals() {
        goalSelector.addGoal(0, new ArmoredCarGoal(this));
        goalSelector.addGoal(0, new TankGunnerGoal(this));
        // Keep vehicle and combat orders ahead of the generic goal installed when SBW equips a gun.
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.15, false));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    public void removeVehicle() {
        combat.releaseSeat();
        super.removeVehicle();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.ARMOR, 12)
                .add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.FOLLOW_RANGE, CombatSenses.SIGHT)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.1);
    }

    @Override
    public @NotNull MobType getMobType() {
        return MobType.ILLAGER;
    }

    @Override
    protected void dropCustomDeathLoot(@NotNull DamageSource source, int looting, boolean recentlyHitIn) {
        if (BattleOrders.tagged(this, "dr_no_drop")) return;
        super.dropCustomDeathLoot(source, looting, recentlyHitIn);
        double roll = random.nextDouble();
        spawnAtLocation(roll < 0.01 ? Items.ENCHANTED_GOLDEN_APPLE : roll < 0.2 ? Items.GOLDEN_APPLE : Items.APPLE);
    }

    @Override
    protected @NotNull SoundEvent getHurtSound(@NotNull DamageSource source) {
        return SoundEvents.PILLAGER_HURT;
    }

    @Override
    protected @NotNull SoundEvent getDeathSound() {
        return SoundEvents.PILLAGER_DEATH;
    }

    @Override
    public @NotNull Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
