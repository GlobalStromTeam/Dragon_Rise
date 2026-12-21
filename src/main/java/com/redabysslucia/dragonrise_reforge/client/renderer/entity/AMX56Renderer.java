package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.redabysslucia.dragonrise_reforge.entities.AMX56Entity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

/** 勒克莱尔的默认、NATO 和 UN 涂装共用同一套模型与履带。 */
public class AMX56Renderer extends AnimatedTrackedVehicleRenderer<AMX56Entity> {
    public AMX56Renderer(EntityRendererProvider.Context renderManager) {
        super(renderManager, "amx56");
    }
}
