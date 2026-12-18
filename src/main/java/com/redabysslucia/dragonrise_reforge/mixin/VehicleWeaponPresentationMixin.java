package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.network.message.receive.SoundClientMessage;
import com.atsuishio.superbwarfare.network.message.receive.VehicleShootClientMessage;
import com.atsuishio.superbwarfare.tools.MinecraftUtil;
import com.atsuishio.superbwarfare.tools.SoundTool;
import com.redabysslucia.dragonrise_reforge.entities.utils.LauncherFireAnimation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.UUID;

@Mixin(value = VehicleEntity.class, remap = false)
public abstract class VehicleWeaponPresentationMixin {
    @Redirect(method = {
            "vehicleShoot(Lnet/minecraft/world/entity/LivingEntity;Ljava/lang/String;Lnet/minecraft/world/phys/Vec3;)V",
            "vehicleShoot(Lnet/minecraft/world/entity/LivingEntity;Ljava/lang/String;Ljava/util/UUID;Lnet/minecraft/world/phys/Vec3;)V",
            "vehicleShoot(Lnet/minecraft/world/entity/LivingEntity;Ljava/util/UUID;Lnet/minecraft/world/phys/Vec3;)V"
    }, at = @At(value = "INVOKE",
            target = "Lcom/atsuishio/superbwarfare/tools/MinecraftUtil;sendPacketToAll(Ljava/lang/Object;)V"),
            require = 0)
    private void dragonrise$deferLauncherAnimation(Object packet) {
        VehicleEntity vehicle = (VehicleEntity) (Object) this;
        if (packet instanceof VehicleShootClientMessage shot
                && LauncherFireAnimation.usesSpawnTiming(vehicle, shot.getWeaponName(),
                        vehicle.getGunData(shot.getWeaponName()))) return;
        MinecraftUtil.sendPacketToAll(packet);
    }

    @Redirect(method = "playShootSound3p(Lnet/minecraft/world/entity/LivingEntity;Lcom/atsuishio/superbwarfare/data/gun/GunData;Lnet/minecraft/world/phys/Vec3;)V",
            at = @At(value = "INVOKE", target = "Lcom/atsuishio/superbwarfare/tools/SoundTool;playDistantSound(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/world/phys/Vec3;FFLnet/minecraft/world/entity/Entity;Lnet/minecraft/server/level/ServerPlayer;)V"),
            require = 0)
    private void dragonrise$separateZbl08Layers(ServerLevel level, SoundEvent sound, Vec3 position,
            float radius, float pitch, Entity sender, net.minecraft.server.level.ServerPlayer excluded) {
        var id = sound.getLocation();
        var vehicle = (VehicleEntity) (Object) this;
        float minimumRatio = -1f;
        if (EntityType.getKey(vehicle.getType()).toString().equals("dragonrise_reforge:zbl08")
                && id.getNamespace().equals("dragonrise_reforge")) {
            minimumRatio = switch (id.getPath()) {
                case "zpt99_fire_3p" -> 0f;
                case "zpt99_fire_3p_far" -> 0.4f / 0.7f;
                case "zpt99_fire_3p_very_far" -> 0.7f;
                default -> -1f;
            };
        }
        if (minimumRatio < 0f) {
            SoundTool.playDistantSound(level, sound, position, radius, pitch, sender, excluded);
            return;
        }
        // Preserve SBW's attenuation and sender exclusion, but make the three packet ranges disjoint.
        double outer = radius * 16.0;
        double inner = outer * minimumRatio;
        UUID senderId = sender == null ? UUID.randomUUID() : sender.getUUID();
        for (var player : level.getPlayers(p -> {
            double distance = p.distanceToSqr(position);
            return distance >= inner * inner && distance < outer * outer;
        })) {
            MinecraftUtil.sendPacketTo(player, new SoundClientMessage(id, position.x, position.y, position.z,
                    radius, pitch, senderId));
        }
    }
}
