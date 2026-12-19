package com.redabysslucia.dragonrise_reforge.mixin;

import com.redabysslucia.dragonrise_reforge.util.R6Monitor;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    /**
     * 遥控本项目无人车且处于第一人称相机类型时，隐藏手持物品（监控平板），
     * 避免无人车视角里看到玩家手上的物品。
     */
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void dr$hideHeldItemForR6Drone(PoseStack poseStack, Camera camera, float partialTick, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        var stack = mc.player.getMainHandItem();
        if (!R6Monitor.isUsing(stack)) return;
        if (com.redabysslucia.dragonrise_reforge.client.R6DroneClientLookup
                .findDrone(mc.player.level(), stack.getOrCreateTag().getString(R6Monitor.LINKED_DRONE)) != null) {
            ci.cancel();
        }
    }
}
