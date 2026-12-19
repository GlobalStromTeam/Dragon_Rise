package com.redabysslucia.dragonrise_reforge.client.renderer.entity.projectile;

import com.atsuishio.superbwarfare.client.renderer.projectile.BasicProjectileRenderer;
import com.redabysslucia.dragonrise_reforge.entities.projectile.AntiTopWireGuideMissileEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

/** SBW 0.8.10 按实体注册名加载模型、贴图和独立的尾焰骨骼，并处理载具挂点。 */
public class AntiTopWireGuideMissileRenderer extends BasicProjectileRenderer<AntiTopWireGuideMissileEntity> {
    public AntiTopWireGuideMissileRenderer(EntityRendererProvider.Context context) {
        super(context, 1f);
    }
}
