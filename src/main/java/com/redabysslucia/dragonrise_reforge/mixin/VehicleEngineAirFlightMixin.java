package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.AirFlightModule;
import com.atsuishio.superbwarfare.physics.NativeAirPlan;
import com.atsuishio.superbwarfare.physics.air.AirCraftKind;
import com.atsuishio.superbwarfare.physics.SavedFlight;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 固定翼的 power 现在是飞控输出。首次装配时把原有油门写入飞控输入。 */
@Mixin(value = AirFlightModule.class, remap = false)
public abstract class VehicleEngineAirFlightMixin {
    @Shadow @Final private NativeAirPlan plan;
    @Shadow @Final private SavedFlight initialFlight;
    @Shadow private volatile double requestedPowerNorm;
    @Shadow private volatile boolean gearUpCommanded;
    @Unique private boolean dragonrise$initialized;

    @Inject(method = "onServerTick", at = @At("HEAD"), require = 1)
    private void dragonrise$restoreControls(VehicleEntity vehicle, ServerLevel level, CallbackInfo ci) {
        if (dragonrise$initialized) return;
        dragonrise$initialized = true;
        if (initialFlight != null || plan.getAirSpec().getKind() != AirCraftKind.FIXED_WING) return;
        if (vehicle.getPersistentData().getBoolean("DragonRiseAirStart")) {
            requestedPowerNorm = vehicle.getPower();
            gearUpCommanded = vehicle.getGearUp();
        }
    }
}
