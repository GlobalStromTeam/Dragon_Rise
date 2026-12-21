package com.redabysslucia.dragonrise_reforge.mixin;

import com.redabysslucia.dragonrise_reforge.entity.vehicle.RealismSteering;
import com.atsuishio.superbwarfare.physics.VehiclePhysicsSpec;
import com.atsuishio.superbwarfare.physics.tracked.TrackedDriveController;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.atsuishio.superbwarfare.physics.RigidState;
import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsModel;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = VehiclePhysics.class, remap = false)
public abstract class SteeringSpecMixin {
    @Unique private static final TagKey<EntityType<?>> DR_STEERING = TagKey.create(
            Registries.ENTITY_TYPE, new ResourceLocation("dragonrise_reforge", "realism_steering"));

    @Inject(method = "buildSpec", at = @At("RETURN"), require = 1)
    private void dr$markSteering(Entity entity, RigidState state, VehiclePhysicsModel model,
                                 CallbackInfoReturnable<VehiclePhysicsSpec> result) {
        ((RealismSteering) (Object) result.getReturnValue()).dr$setRealismSteering(entity.getType().is(DR_STEERING));
    }
}
