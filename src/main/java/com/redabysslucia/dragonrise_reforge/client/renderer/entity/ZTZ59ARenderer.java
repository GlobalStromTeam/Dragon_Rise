package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.redabysslucia.dragonrise_reforge.entities.ZTZ59AEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

/** The Type 59 and T-55A share the same running gear and fallback belt path. */
public class ZTZ59ARenderer extends AnimatedTrackedVehicleRenderer<ZTZ59AEntity> {
    public ZTZ59ARenderer(EntityRendererProvider.Context context) {
        super(context, "ztz59a");
    }
}
