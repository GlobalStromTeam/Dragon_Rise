package com.redabysslucia.dragonrise_reforge.entities.utils;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 旧的座位 HUD 覆盖贴图接口。
 *
 * <p><b>已经废弃、不再被读取</b>：{@code VehicleBackgroundOverlay} 现在只认载具数据包里的
 * {@code Seats[i].OverlayTexture}（首次实现见 {@code ZTZ99AEntity} / {@code T80Entity} /
 * {@code M113Entity} / {@code M4A2105Entity} / {@code Pak40Entity}，这些贴图已经搬进各自 JSON）。
 * 新载具不要再实现本接口——直接在座位里填字段，没填就是没有叠层。</p>
 */
@Deprecated
public interface IVehicleBackground {

    @OnlyIn(Dist.CLIENT)
    ResourceLocation getBackgroundTexture();

    @OnlyIn(Dist.CLIENT)
    default boolean shouldRenderBackground() {
        return true;
    }

    @OnlyIn(Dist.CLIENT)
    default float getBackgroundAlpha() {
        return 1.0f;
    }

    @OnlyIn(Dist.CLIENT)
    default boolean keepAspectRatio() {
        return true;
    }

    @OnlyIn(Dist.CLIENT)
    default float getBackgroundAspectRatio() {
        return 1.0f;
    }

    @OnlyIn(Dist.CLIENT)
    default boolean scaleByHeight() {
        return false;
    }
}
