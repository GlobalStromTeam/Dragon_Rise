package com.redabysslucia.dragonrise_reforge.mixin;

import com.redabysslucia.dragonrise_reforge.client.toolgun.ToolScreen;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=Camera.class,priority=850)
abstract class ToolSeatCameraMixin {
    @Shadow protected abstract void setPosition(double x,double y,double z);
    @Shadow protected abstract void setRotation(float yaw,float pitch);

    @Inject(method="setup",at=@At("RETURN"))
    private void dr$seatCamera(BlockGetter level,Entity entity,boolean detached,boolean mirrored,float tick,CallbackInfo ci) {
        var mc=Minecraft.getInstance();
        if ((Object)this!=mc.gameRenderer.getMainCamera() || !(mc.screen instanceof ToolScreen editor) || !editor.insideSeat()) return;
        var view=editor.seatView(tick);
        if (view==null) return;
        var eye=view.eye();
        setPosition(eye.x,eye.y,eye.z);
        setRotation(view.yaw(),view.pitch());
    }
}
