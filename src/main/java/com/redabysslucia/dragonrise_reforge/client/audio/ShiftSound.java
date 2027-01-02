package com.redabysslucia.dragonrise_reforge.client.audio;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.client.driving.VehicleRpm;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** 每辆车每次实际切挡只播放一次。显示层短暂的 N 不触发声音。 */
final class ShiftSound {
    private static final ResourceLocation SHIFT = new ResourceLocation("dragonrise_reforge", "gearbox_shift");
    private static final Map<VehicleEntity, Integer> LAST_GEAR = new IdentityHashMap<>();

    private ShiftSound() {}

    static void tick(VehicleEntity vehicle) {
        int slot = VehicleRpm.of(vehicle).slot();
        Integer previous = LAST_GEAR.put(vehicle, slot);
        if (previous == null || previous == slot) return;
        var event = ToolAudio.event(com.redabysslucia.dragonrise_reforge.toolgun.Tuning.values(vehicle),"shift",ForgeRegistries.SOUND_EVENTS.getValue(SHIFT));
        if (event == null) return;
        float pitch = 0.92f + vehicle.level().getRandom().nextFloat() * 0.16f;
        Minecraft.getInstance().getSoundManager().play(new VehicleOneShotSound(vehicle, event, ToolAudio.cabin(vehicle)*ToolAudio.read(vehicle,"shift.gain",.55f), pitch*ToolAudio.read(vehicle,"shift.pitch",1)));
    }

    static void retain(Set<Integer> budget) {
        LAST_GEAR.keySet().removeIf(vehicle -> vehicle.isRemoved() || !budget.contains(vehicle.getId()));
    }

    static void clear() {
        LAST_GEAR.clear();
    }
}
