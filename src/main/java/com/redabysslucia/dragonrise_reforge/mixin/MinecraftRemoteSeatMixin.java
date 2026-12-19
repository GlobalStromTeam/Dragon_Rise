package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.event.ManualAircraftControls;
import com.redabysslucia.dragonrise_reforge.util.RemotePilotHelper;
import com.redabysslucia.dragonrise_reforge.network.ModNetwork;
import com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSwitchMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在 SBW 的同名注入之前处理遥控换座。RCEntity 不允许原版换座，附属只更换虚拟席位。
 * 普通数字键仍由 SBW 处理，让切换武器冷却和本地动画保持同步。
 */
@Mixin(value = Minecraft.class, priority = 1500)
public class MinecraftRemoteSeatMixin {
    @Inject(method = "handleKeybinds()V", at = @At("HEAD"), cancellable = true)
    private void dragonrise$remoteSeatSwitch(CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !ManualAircraftControls.seatModifier(player).isDown()) return;
        var aircraft = RemotePilotHelper.remoteAircraft(player);
        if (aircraft == null) return;

        for (int index = 0; index < mc.options.keyHotbarSlots.length; index++) {
            var key = mc.options.keyHotbarSlots[index];
            boolean clicked = key.consumeClick();
            if (!clicked && !key.isDown()) continue;
            if (clicked && index < aircraft.getMaxPassengers()) {
                ModNetwork.PACKET_HANDLER.sendToServer(new RemoteSeatSwitchMessage(index));
            }
            ci.cancel();
            return;
        }
    }
}
