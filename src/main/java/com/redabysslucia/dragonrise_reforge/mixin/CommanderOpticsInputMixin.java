package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.event.ClickEventHandler;
import com.redabysslucia.dragonrise_reforge.client.overlay.CommanderOptics;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Use SBW's hold/toggle/controller input paths, before they fall back to a handheld gun. */
@Mixin(value = ClickEventHandler.class, remap = false)
public class CommanderOpticsInputMixin {
    @Inject(method = "handleWeaponUsePress", at = @At("HEAD"), cancellable = true)
    private void dr$observerPress(Player player, ItemStack stack, CallbackInfo ci) {
        if (CommanderOptics.press(player)) ci.cancel();
    }

    @Inject(method = "handleWeaponUseRelease", at = @At("HEAD"), cancellable = true)
    private void dr$observerRelease(CallbackInfo ci) {
        if (CommanderOptics.release()) ci.cancel();
    }
}
