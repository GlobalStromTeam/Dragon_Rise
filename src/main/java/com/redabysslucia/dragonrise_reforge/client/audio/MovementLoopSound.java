package com.redabysslucia.dragonrise_reforge.client.audio;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModSounds;
import com.redabysslucia.dragonrise_reforge.client.driving.VehicleRpm;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraftforge.registries.ForgeRegistries;

/** 履带或车轮的行驶循环音。速度决定音高与音量，实例由 VehicleAudioManager 回收。 */
public class MovementLoopSound extends AbstractTickableSoundInstance {

    private static final float BASE_VOLUME = 0.9f;
    private static final float VOLUME_LERP = 0.18f;
    private static final float MIN_VOLUME = 0.002f;

    private final VehicleEntity vehicle;
    private float volumeNow = MIN_VOLUME;
    private float targetVolume;

    public MovementLoopSound(VehicleEntity vehicle) {
        super(resolveSound(vehicle), SoundSource.AMBIENT, vehicle.level().getRandom());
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

    static SoundEvent resolveSound(VehicleEntity vehicle) {
        return ToolAudio.event(com.redabysslucia.dragonrise_reforge.toolgun.Tuning.values(vehicle),"track",original(vehicle));
    }
    static SoundEvent original(VehicleEntity vehicle) {
        EngineType type = vehicle.computed().getEngineType();
        if (type == EngineType.TRACK) {
            // 履带滚动改用自备素材；事件缺失时退回 SBW 的 track_vehicle_step
            SoundEvent own = ForgeRegistries.SOUND_EVENTS.getValue(
                    new ResourceLocation("dragonrise_reforge", "track_roll"));
            return own != null ? own : ModSounds.TRACK_VEHICLE_STEP.get();
        }
        // 轮式必须用「轮滚」事件，不能用 dragonrise_reforge:wheel_loop1
        // （后者是轮式载具的引擎音，两层同播会拍频）
        return ModSounds.WHEEL_VEHICLE_STEP.get();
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
        boolean inBudget = VehicleAudioManager.isInBudget(this.vehicle.getId());
        this.targetVolume = inBudget ? ToolAudio.cabin(vehicle)*ToolAudio.read(vehicle,"track.gain",BASE_VOLUME) * Mth.clamp(rpm.speedNorm() * 1.6f, 0f, 1f) : 0f;
        this.volumeNow = Mth.lerp(VOLUME_LERP, this.volumeNow, this.targetVolume);

        if (this.volumeNow < MIN_VOLUME) {
            this.volumeNow = MIN_VOLUME;
        }

        this.volume = targetVolume==0 && volumeNow<=MIN_VOLUME?0:this.volumeNow;
        this.pitch = Mth.clamp(ToolAudio.read(vehicle,"track.pitch",1)*Mth.lerp(rpm.speedNorm(), 0.92f, 1.55f),.5f,2f);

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
}
