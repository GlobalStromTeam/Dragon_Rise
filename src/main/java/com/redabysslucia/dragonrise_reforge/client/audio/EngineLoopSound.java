package com.redabysslucia.dragonrise_reforge.client.audio;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/**
 * 引擎循环音（单层）。
 *
 * <p>只做一件事：把 {@link VehicleRpm} 算出来的转速换成音高播出去。
 * 履带默认素材 {@code dragonrise_reforge:tank_engine_high}：
 * 1000 转 = 音高 0.8、3000 转 = 音高 2.0，中间线性。
 *
 * <p>实例常驻：不该响的时候只把目标音量压到 0，不 stop 再重建
 * （重建要从最小音量淡入约 1 秒，换挡/减速时会听出"断一下"）。
 */
public class EngineLoopSound extends AbstractTickableSoundInstance {

    private static final float VOLUME_LERP = 0.25f;
    /** 最小非零音量：0 会被 SoundEngine 直接丢弃（"Skipped playing sound ..., volume was zero."） */
    private static final float MIN_VOLUME = 0.002f;

    private final VehicleEntity vehicle;
    private float volumeNow = MIN_VOLUME;
    private float targetVolume;
    private float pitchNow = 1f;

    public EngineLoopSound(VehicleEntity vehicle, SoundEvent sound) {
        super(sound, SoundSource.AMBIENT, vehicle.level().getRandom());
        this.vehicle = vehicle;
        this.looping = true;
        this.delay = 0;
        this.attenuation = Attenuation.LINEAR;
        this.volume = MIN_VOLUME;
        this.pitch = 1f;
        this.x = vehicle.getX();
        this.y = vehicle.getY();
        this.z = vehicle.getZ();
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        if (this.vehicle.isRemoved() || this.vehicle.level() == null) {
            this.stop();
            return;
        }

        VehicleRpm rpm = VehicleRpm.of(this.vehicle);
        boolean audible = VehicleAudioManager.shouldBeHeard(this.vehicle)
                && VehicleAudioManager.isInBudget(this.vehicle.getId());

        this.targetVolume = audible ? rpm.volume() : 0f;
        this.volumeNow = Mth.lerp(VOLUME_LERP, this.volumeNow, this.targetVolume);
        if (this.volumeNow < MIN_VOLUME) {
            this.volumeNow = MIN_VOLUME;
        }

        this.volume = this.volumeNow;
        this.pitch = rpm.pitchLerp(0f);
        this.pitchNow = this.pitch;

        this.x = this.vehicle.getX();
        this.y = this.vehicle.getY();
        this.z = this.vehicle.getZ();
    }

    public void stopNow() {
        this.stop();
    }

    public float volumeNow() {
        return this.volumeNow;
    }

    public float targetVolume() {
        return this.targetVolume;
    }

    public float pitchNow() {
        return this.pitchNow;
    }
}
