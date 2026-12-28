package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * SBW 仅在接收玩家网络包时把输入提交给原生行走模块。NPC 直接调用 processInput，
 * 同样需要在服务端提交牵引、转向和制动请求，发动机启动及能量消耗仍由原生模块处理。
 */
@Mixin(value = VehicleEntity.class, remap = false)
public abstract class VehicleMovementMessageAdvancedMixin {
    @Inject(method = "processInput(S)V", at = @At("TAIL"), require = 1)
    private void dragonrise$groundNpcInput(short keys, CallbackInfo ci) {
        var vehicle = (VehicleEntity) (Object) this;
        if (vehicle.level().isClientSide) return;
        var driver = vehicle.getActiveDriver();
        if (driver == null || driver instanceof Player) return;
        var body = VehiclePhysics.INSTANCE.readyBody$superbwarfare(vehicle);
        if (body == null || body.getGroundModule() == null) return;
        double throttle = Boolean.compare(vehicle.forwardInputDown(), vehicle.backInputDown());
        double steer = Boolean.compare(vehicle.leftInputDown(), vehicle.rightInputDown());
        boolean brake = vehicle.canGroundJump() ? vehicle.downInputDown() : vehicle.upInputDown();
        body.getGroundModule().setDriverInput(body, throttle, steer, brake);
    }
}
