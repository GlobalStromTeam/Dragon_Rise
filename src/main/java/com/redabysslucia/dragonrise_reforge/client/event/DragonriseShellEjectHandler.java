package com.redabysslucia.dragonrise_reforge.client.event;

import com.atsuishio.superbwarfare.api.event.ClientVehicleFireEvent;
import com.atsuishio.superbwarfare.client.animation.AnimationPlayType;
import com.atsuishio.superbwarfare.client.animation.entity.VehicleAnimationInstance;
import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;

/**
 * 补播放物理后坐载具的开火辅助动画（如主炮抛壳与抛壳窗开合）。
 *
 * <p>在 SuperbWarfare 0.8.10 中，当主炮接入多体物理后坐滑轨（{@code hasPhysicalBarrelRecoil} 且
 * {@code drivesRecoilSlide == true}）时，{@code VehicleAnimationContext.fire()} 会为避免炮管双重后坐而
 * 直接提前 return，导致同一条 {@code Animations.Fire} 动画里的抛壳窗/弹壳骨骼（如 ZTZ-99A 的
 * {@code bone19}/{@code Cartridgecase}、ZBD-04A 的 {@code bone3}/{@code shell}）也被一并屏蔽。
 *
 * <p>本监听器在不改动 superb 源码的前提下，仅在 {@code VehicleAnimationContext.fire()} 确定已跳过该次开火、
 * 且武器显式配置了 {@code Animations.Fire} 时，通过 {@code playAnimation} 补播该剪辑（相应剪辑需已剔除
 * 物理后坐骨骼关键帧，避免双重后坐）。
 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class DragonriseShellEjectHandler {

    private DragonriseShellEjectHandler() {
    }

    @SubscribeEvent
    public static void onClientVehicleFire(ClientVehicleFireEvent event) {
        VehicleEntity vehicle = event.getVehicle();
        if (vehicle == null) return;

        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(vehicle.getType());
        if (entityId == null || !Dragonrise_reforge.MODID.equals(entityId.getNamespace())) {
            return;
        }

        String animName = event.getAnimationName();
        if (animName == null || animName.isBlank()) {
            return;
        }

        if (!VehiclePhysics.INSTANCE.hasPhysicalBarrelRecoil(vehicle)) {
            return;
        }

        String weaponName = event.getWeaponName();
        if (weaponName == null) {
            weaponName = vehicle.getGunName(vehicle.getSeatIndex(event.getShooter()));
        }
        if (weaponName == null) {
            return;
        }

        GunData gunData = resolveGunData(vehicle, weaponName);
        boolean skippedBySimulation = gunData != null
                ? VehiclePhysics.INSTANCE.drivesRecoilSlide(gunData, vehicle)
                : "cannon".equalsIgnoreCase(weaponName);
        if (!skippedBySimulation) {
            return;
        }

        VehicleAnimationInstance<?> animInstance = vehicle.getAnimationInstance();
        if (animInstance == null) {
            return;
        }
        animInstance.getContext().playAnimation(animName, AnimationPlayType.PLAY_ONCE_STOP, 0);
    }

    private static GunData resolveGunData(VehicleEntity vehicle, String weaponName) {
        GunData direct = vehicle.getGunData(weaponName);
        if (direct != null) {
            return direct;
        }
        for (Map.Entry<String, GunData> entry : vehicle.getGunDataMap().entrySet()) {
            if (entry.getKey().equalsIgnoreCase(weaponName)) {
                return entry.getValue();
            }
        }
        return null;
    }
}
