package com.redabysslucia.dragonrise_reforge.client.audio;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * 跟随载具位置播放的一次性音效（引擎启动、换挡咔哒）。
 *
 * <p>不做 tick 追踪、不循环：`AbstractSoundInstance` 播完由 SoundEngine 自动回收。
 * 用 `Attenuation.LINEAR` 保证远处按距离衰减，音量/音高在构造时定死。
 */
public class VehicleOneShotSound extends AbstractSoundInstance {

    public VehicleOneShotSound(VehicleEntity vehicle, SoundEvent sound, float volume, float pitch) {
        super(sound, SoundSource.NEUTRAL, vehicle.level().getRandom());
        this.volume = volume;
        this.pitch = pitch;
        this.attenuation = Attenuation.LINEAR;
        this.x = vehicle.getX();
        this.y = vehicle.getY();
        this.z = vehicle.getZ();
    }
}
