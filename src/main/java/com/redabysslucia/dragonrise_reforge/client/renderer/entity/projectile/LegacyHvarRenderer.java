package com.redabysslucia.dragonrise_reforge.client.renderer.entity.projectile;

import com.atsuishio.superbwarfare.client.renderer.projectile.BasicProjectileRenderer;
import com.redabysslucia.dragonrise_reforge.entities.projectile.LegacyHvarEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

public class LegacyHvarRenderer extends BasicProjectileRenderer<LegacyHvarEntity> {
    public LegacyHvarRenderer(EntityRendererProvider.Context context) { super(context, 1.0f); }
}
