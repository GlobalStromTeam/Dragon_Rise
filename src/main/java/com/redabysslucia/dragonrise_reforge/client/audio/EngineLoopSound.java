package com.redabysslucia.dragonrise_reforge.client.audio;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModSounds;
import com.redabysslucia.dragonrise_reforge.client.driving.VehicleRpm;
import com.redabysslucia.dragonrise_reforge.powertrain.PowertrainSpec;
import com.redabysslucia.dragonrise_reforge.powertrain.VehiclePowertrain;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

/** 以物理转速定基音，负载控制力度，拖挡时降低音高并加入脉动。 */
public class EngineLoopSound extends AbstractTickableSoundInstance {

    private static final float DEFAULT_VOLUME = 0.6f;
    private static final float STEER_VOLUME_GAIN = 0.12f;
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

    static float pitch(PowertrainSpec spec, float rpm) {
        float t = Mth.clamp((rpm - spec.idleRpm()) / (spec.maxRpm() - spec.idleRpm()), -0.20f, 1f);
        return Mth.clamp(spec.pitchIdle() + t * (spec.pitchMax() - spec.pitchIdle()), 0.5f, 2f);
    }

    static float volume(VehicleEntity vehicle, VehicleRpm rpm) {
        if (rpm.isStalled()) return 0f;
        float intensity = 0.70f + 0.37f * rpm.load() + 0.07f * Math.abs(rpm.power());
        return Math.min(1f, staticVolume(vehicle) * intensity * (1f + STEER_VOLUME_GAIN * rpm.steer()));
    }

    static float pitch(VehicleRpm rpm, float pulse) {
        float base = pitch(rpm.spec(), rpm.rpm());
        float depth = 0.025f * rpm.load() + rpm.lug() * (0.13f + 0.035f * pulse);
        return Mth.clamp(base * (1f - depth), 0.5f, 2f);
    }

    /** 载具 JSON 里 {@code EngineInfo.EngineSoundVolume} 的静态值（不随油门缩放）；缺失时用默认值。 */
    static float staticVolume(VehicleEntity vehicle) {
        return Math.max(0f, VehiclePowertrain.engineNumber(vehicle, "EngineSoundVolume", DEFAULT_VOLUME));
    }

    @Nullable
    static SoundEvent resolveSound(VehicleEntity vehicle) {
        String configured = VehicleRpm.of(vehicle).spec().sound();
        if (configured != null) {
            ResourceLocation id = ResourceLocation.tryParse(configured);
            SoundEvent event = id == null ? null : ForgeRegistries.SOUND_EVENTS.getValue(id);
            if (event != null) {
                return event;
            }
        }
        if (vehicle.computed().getEngineType() == EngineType.TRACK) {
            return ForgeRegistries.SOUND_EVENTS.getValue(
                    new ResourceLocation("dragonrise_reforge", "tank_engine_high"));
        }
        SoundEvent fromData = vehicle.computed().getEngineSound();
        if (fromData != null) {
            return fromData;
        }
        SoundEvent own = ForgeRegistries.SOUND_EVENTS.getValue(
                new ResourceLocation("dragonrise_reforge", "wheel_loop1"));
        return own != null ? own : ModSounds.WHEEL_VEHICLE_STEP.get();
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

        this.targetVolume = audible ? volume(this.vehicle, rpm) : 0f;
        this.volumeNow = Mth.lerp(VOLUME_LERP, this.volumeNow, this.targetVolume);
        if (this.volumeNow < MIN_VOLUME) {
            this.volumeNow = MIN_VOLUME;
        }

        float pulse = rpm.lug() > 0.01f ? Mth.sin(vehicle.tickCount * 1.77f) : 0f;
        this.volume = Math.min(1f, volumeNow * (1f + 0.17f * rpm.lug() * pulse));
        this.pitch = pitch(rpm, pulse);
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
