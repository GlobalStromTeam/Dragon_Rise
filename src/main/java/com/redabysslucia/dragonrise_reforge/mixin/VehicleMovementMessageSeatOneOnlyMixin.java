package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.network.message.send.VehicleMovementMessage;
import com.redabysslucia.dragonrise_reforge.util.RemotePilotHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Supplier;

/** RC 操作者也是实体乘客。只有处于驾驶席时才可更新驾驶输入。 */
@Mixin(value = VehicleMovementMessage.class, remap = false)
public class VehicleMovementMessageSeatOneOnlyMixin {

    @Inject(method = "handler(Ljava/util/function/Supplier;)V", at = @At("HEAD"),
            cancellable = true)
    private void dragonrise$onlySeatOneDrives(Supplier<NetworkEvent.Context> ctx, CallbackInfo ci) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null && RemotePilotHelper.remoteSeat(sender) > 0) {
            ci.cancel();    // 非 1 号席位的遥控者：不参与驾驶操纵
        }
    }
}
