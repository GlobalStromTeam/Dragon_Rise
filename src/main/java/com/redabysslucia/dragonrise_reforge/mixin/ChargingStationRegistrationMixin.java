package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.init.ModBlocks;
import com.atsuishio.superbwarfare.init.ModItems;
import com.atsuishio.superbwarfare.item.blockitem.ChargingStationBlockItem;
import kotlin.jvm.JvmClassMappingKt;
import kotlin.reflect.KClass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** SBW 03cec170 的普通充电站改用了带 Block 的构造函数，注册器仍按无参构造创建它。 */
@Mixin(value = ModItems.class, remap = false)
public class ChargingStationRegistrationMixin {
    @Inject(method = "getInstanceOrCreate", at = @At("HEAD"), cancellable = true)
    private void dragonrise$createChargingStation(KClass<?> type, CallbackInfoReturnable<Object> cir) {
        if (JvmClassMappingKt.getJavaClass(type) == ChargingStationBlockItem.class) {
            cir.setReturnValue(new ChargingStationBlockItem(ModBlocks.CHARGING_STATION.get()));
        }
    }
}
