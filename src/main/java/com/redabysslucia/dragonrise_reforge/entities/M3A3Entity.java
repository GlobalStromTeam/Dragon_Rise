package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.client.animation.AnimationPlayType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.entities.utils.M3A3ModelTransforms;
import com.redabysslucia.dragonrise_reforge.entities.utils.AddonArmorHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Quaterniond;

import java.util.UUID;

@SuppressWarnings("removal")
public class M3A3Entity extends VehicleEntity implements AddonArmorVehicle {

    // 保留同步字段顺序，避免改变附加装甲的同步编号。双端创建时即为完全展开。
    private static final int RACK_DEPLOYED = 2;
    public static final EntityDataAccessor<Integer> MISSILE_STATE =
            SynchedEntityData.defineId(M3A3Entity.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> DEPLOY_TIMER =
            SynchedEntityData.defineId(M3A3Entity.class, EntityDataSerializers.INT);

    /** 附加装甲（TUSK）是否已安装：驱动 {@code move_tusk} 骨骼显隐，同时决定最大生命值上限 */
    public static final EntityDataAccessor<Boolean> ADDON_ARMOR_INSTALLED =
            SynchedEntityData.defineId(M3A3Entity.class, EntityDataSerializers.BOOLEAN);

    /**
     * defineSynchedData 是否已经跑完。
     * super 的 defineSynchedData 会用 getMaxHealth() 初始化 HEALTH，那一刻本类的同步位还没定义，
     * 所以 getMaxHealth() 必须先判断这个标志，否则会抛 "数据参数未注册"。
     */
    private boolean addonArmorDataReady;

    public M3A3Entity(EntityType<M3A3Entity> type, Level world) {
        super(type, world);
        getPositionTransform().put("Tow", this::getTowTransform);
        getRotationTransform().put("Tow", ticks -> getTowTransform(ticks).getNormalizedRotation(new Quaterniond()));
    }

    public float getMissileRackRoll() {
        return M3A3ModelTransforms.rackRollDegrees(getMissileState(), getDeployTimer());
    }

    public Matrix4d getTowTransform(float partialTicks) {
        return M3A3ModelTransforms.towTransform(getTurretTransform(0, partialTicks), getMissileRackRoll());
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(MISSILE_STATE, RACK_DEPLOYED);
        this.entityData.define(DEPLOY_TIMER, 0);
        this.entityData.define(ADDON_ARMOR_INSTALLED, false);
        this.addonArmorDataReady = true;
    }

    @Override
    public float getMaxHealth() {
        return AddonArmorHelper.maxHealth(super.getMaxHealth(),
                this.addonArmorDataReady && this.entityData.get(ADDON_ARMOR_INSTALLED));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag compound) {
        super.addAdditionalSaveData(compound);
        compound.putBoolean("TuskInstalled", hasAddonArmor());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag compound) {
        super.readAdditionalSaveData(compound);
        if (compound.contains("TuskInstalled")) {
            setAddonArmor(compound.getBoolean("TuskInstalled"));
        }
    }

    @Override
    public boolean hasAddonArmor() {
        return this.entityData.get(ADDON_ARMOR_INSTALLED);
    }

    @Override
    public void setAddonArmor(boolean installed) {
        this.entityData.set(ADDON_ARMOR_INSTALLED, installed);
    }

    @Override
    public void vehicleShoot(LivingEntity living, UUID uuid, Vec3 targetPos) {
        int seatIndex = getSeatIndex(living);
        int selectedWeapon = seatIndex >= 0 ? getSelectedWeapon(seatIndex) : -1;

        // 客户端：主炮（索引 0）开火时播放一次性后坐动画
        if (level().isClientSide && selectedWeapon == 0) {
            var ani = getAnimationInstance();
            if (ani != null) {
                ani.getContext().playAnimation("animation.m3a3.main_cannon", AnimationPlayType.PLAY_ONCE_STOP, 0);
            }
        }

        // 导弹交给 SBW 校验弹药、装填与射速，不再按车速或发射架状态拦截。
        super.vehicleShoot(living, uuid, targetPos);
    }

    public int getMissileState() {
        return this.entityData.get(MISSILE_STATE);
    }

    public int getDeployTimer() {
        return this.entityData.get(DEPLOY_TIMER);
    }

    public boolean shouldShowMissileOn(VehicleEntity vehicle, int missileWeaponIndex) {
        for (var passenger : vehicle.getPassengers()) {
            int seatIndex = vehicle.getSeatIndex(passenger);
            if (seatIndex < 0) continue;

            int currentWeaponIndex = vehicle.getSelectedWeapon(seatIndex);
            if (currentWeaponIndex != missileWeaponIndex) continue;

            var gunData = vehicle.getGunData(seatIndex);
            if (gunData != null && (gunData.ammo.get() > 0 || gunData.backupAmmoCount.get() > 0)) {
                return true;
            }
        }
        return false;
    }
}
