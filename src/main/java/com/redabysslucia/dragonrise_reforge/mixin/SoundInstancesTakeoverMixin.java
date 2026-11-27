package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModSoundInstances;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.audio.VehicleAudioManager;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 完全接管 SBW 的【载具循环音】链路。
 *
 * <p>SBW 把载具音效做成 8 个静态 {@code Consumer<VehicleEntity>}（在 {@code ModSoundInstances.init()} 里赋值），
 * 由 {@code VehicleEntity.tick()} 在状态边沿触发。其中三条是**循环音**，会与我们的实例互相打架：
 * <ul>
 *   <li>{@code playEngineSound} → {@code VehicleSoundInstance$EngineSound}（pitch 只跟 power、熄火即 die）</li>
 *   <li>{@code playTrackSound} → {@code VehicleSoundInstance$TrackSound}（pitch 写死 1.0、volume 跟速度）</li>
 *   <li>{@code playSwimSound} → {@code VehicleSoundInstance$SwimSound}（涉水循环音，水里会与引擎层叠加）</li>
 * </ul>
 *
 * <p>这三条全部改由 {@link VehicleAudioManager} 负责（水域不再切换成 SBW 的 swim 循环音，
 * 引擎层继续播放，避免两条 loop 叠加拍频）。
 *
 * <p>其余五条是**事件型**（一次性）音效，与循环音无关，保持 SBW 原实现：
 * {@code playHornSound}（喇叭）、{@code playStukaSound}（俯冲哨）、{@code playHeliCrashSound}（坠机）、
 * {@code playVehicleSkipSound}（触地/跳跃）、{@code playFireSound}（开火）。
 *
 * <p>注入点是 {@code init()} 的 TAIL：无论 SBW 在哪个 {@code enqueueWork} 里初始化，
 * TAIL 一定在它赋值之后执行，不依赖事件顺序。
 */
@Mixin(value = ModSoundInstances.class, remap = false)
public class SoundInstancesTakeoverMixin {

    @Inject(method = "init", at = @At("TAIL"))
    private void dragonrise$takeoverVehicleLoops(CallbackInfo ci) {
        VehicleEntity.playEngineSound = VehicleAudioManager::playEngine;
        VehicleEntity.playTrackSound = VehicleAudioManager::playTrack;
        // 涉水循环音：置空操作，避免与引擎层叠加（水域仍由我们的引擎层发声）
        VehicleEntity.playSwimSound = vehicle -> {
        };
        Dragonrise_reforge.LOGGER.info("[DR-AUDIO] 已接管 SBW 载具循环音：engine / track / swim -> VehicleAudioManager"
                + "（horn / stuka / heliCrash / skip / fire 仍走 SBW）");
    }
}
