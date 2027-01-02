package com.redabysslucia.dragonrise_reforge.mixin;

import com.redabysslucia.dragonrise_reforge.client.toolgun.ToolScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
abstract class ToolSeatVisibilityMixin {
    @Inject(method="shouldRender",at=@At("HEAD"),cancellable=true)
    private void dr$seatCutaway(Entity entity,Frustum frustum,double x,double y,double z,CallbackInfoReturnable<Boolean> ci) {
        if (Minecraft.getInstance().screen instanceof ToolScreen editor && editor.hideForSeat(entity)) ci.setReturnValue(false);
    }
}
