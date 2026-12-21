package com.redabysslucia.dragonrise_reforge.client.overlay;

import com.atsuishio.superbwarfare.client.RenderHelper;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.event.ClientEventHandler;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/**
 * 载具座位 HUD 覆盖层（炮镜 / 观察窗）。
 *
 * <p><b>唯一来源</b>：载具 JSON 的 {@code Seats[当前座位].OverlayTexture}
 * （由 {@link SeatOverlayTextureLoader} 解析并同步到客户端）。</p>
 *
 * <ul>
 *   <li>写了路径 → 显示该贴图；</li>
 *   <li>写了 {@code ""} / {@code "none"} → 该座位明确不显示；</li>
 *   <li><b>没写字段 = 没有叠层</b>：新载具必须手填字段，代码不再按武器位自动分配。</li>
 * </ul>
 *
 * <p>原来 5 个实体类（{@code ZTZ99AEntity} / {@code T80Entity} / {@code M113Entity} /
 * {@code M4A2105Entity} / {@code Pak40Entity}）里的硬编码贴图已经搬进各自 JSON 的座位字段，
 * 类里的 {@code IVehicleBackground} 实现已移除 —— 贴图只认座位字段。</p>
 */
@OnlyIn(Dist.CLIENT)
public class VehicleBackgroundOverlay implements IGuiOverlay {
    public static final String ID = Dragonrise_reforge.MODID + "_vehicle_background";

    private float scopeScale = 1f;

    @Override
    public void render(ForgeGui gui, GuiGraphics guiGraphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = gui.getMinecraft();
        Player player = mc.player;

        if (player == null || player.isSpectator()) {
            scopeScale = 1f;
            return;
        }
        boolean inOpticsView = mc.options.getCameraType() == CameraType.FIRST_PERSON
                || ClientEventHandler.zoomVehicle;
        if (!inOpticsView) {
            scopeScale = 1f;
            return;
        }

        ResourceLocation texture = resolveOverlayTexture(player);
        if (texture == null) {
            scopeScale = 1f;
            return;
        }

        var poseStack = guiGraphics.pose();
        poseStack.pushPose();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.blendFuncSeparate(
            GlStateManager.SourceFactor.SRC_ALPHA,
            GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
            GlStateManager.SourceFactor.ONE,
            GlStateManager.DestFactor.ZERO
        );
        RenderSystem.setShaderColor(1, 1, 1, 1);

        scopeScale = (float) Mth.lerp(0.5f * partialTick, scopeScale, 1.35f);
        float f = Math.min(screenWidth, screenHeight);
        float f1 = Math.min((float) screenWidth / f, (float) screenHeight / f) * scopeScale;
        float i = Mth.floor(f * f1);
        float j = Mth.floor(f * f1);
        float k = (screenWidth - i) / 2f;
        float l = (screenHeight - j) / 2f;
        float w = i * 21 / 9;
        RenderHelper.INSTANCE.blit(guiGraphics.pose(), texture, k - (2 * w / 7), l, w, j, -1, 0f);
        CommanderOptics.render(player, guiGraphics, screenWidth, screenHeight);

        poseStack.popPose();
    }

    // ------------------------------------------------------------------ 贴图解析

    private static ResourceLocation resolveOverlayTexture(Player player) {
        if (!(player.getVehicle() instanceof VehicleEntity vehicle)) {
            return null;
        }

        int seat = vehicle.getSeatIndex(player);
        if (seat < 0) {
            return null;
        }

        ResourceLocation vehicleId = EntityType.getKey(vehicle.getType());
        if (!SeatOverlayTextureLoader.isConfigured(vehicleId, seat)) {
            // 没写字段 = 没有叠层（新载具必须手填 Seats[i].OverlayTexture）
            return null;
        }
        // 写了字段：有路径就显示，空串 = 显式关闭
        return SeatOverlayTextureLoader.texture(vehicleId, seat);
    }
}
