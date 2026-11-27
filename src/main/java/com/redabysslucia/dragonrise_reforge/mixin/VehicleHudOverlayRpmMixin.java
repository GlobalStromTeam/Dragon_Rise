package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.client.overlay.VehicleHudOverlay;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.FormatTool;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.audio.VehicleRpm;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Locale;

/**
 * 在官方载具 HUD 的「XX KM/H」车速读数右侧，实时补一段「转速 + 挡位」。
 *
 * <p>官方在 {@code VehicleHudOverlay#renderSpeedInfo} 里画车速：
 * <pre>
 *   guiGraphics.drawString(font, Component.literal(FormatTool.format0D(absSpeed*72, " KM/H")),
 *                          85, screenHeight - 22 - armorPlateHeight, -1, false);
 * </pre>
 * 这里注入到该方法 TAIL，用**同一行**的 x 偏移画转速，因此分辨率、GUI Scale、
 * 护甲板高度补偿（{@code armorPlateHeight}）全部自动对齐，不会和下面的交互提示
 * （{@code renderHoverInfo} 在 {@code height - 13 - armorPlateHeight}）打架。
 *
 * <p>数值来自 {@link VehicleRpm}：{@code rpmLerp(partialTick)} 是插值后的转速，
 * 每 tick 更新、每帧插值，显示和声音用的是同一份状态。
 *
 * <p>{@code require = 0}：纯外观，SBW 改实现时最多是没有转速显示，不会让客户端起不来。
 */
@Mixin(value = VehicleHudOverlay.class, remap = false)
public class VehicleHudOverlayRpmMixin {

    /** 车速读数在官方实现里的左边界（与 renderSpeedInfo 一致） */
    private static final int SPEED_TEXT_X = 85;
    /** 转速文字与车速文字之间的间距 */
    private static final int RPM_GAP = 6;
    /** 挡位与转速之间的间距 */
    private static final int GEAR_GAP = 4;
    /**
     * 相对车速文字的竖直偏移（像素）。0 = 与车速同一行（右侧，永不与任何 HUD 文字冲突）；
     * 改成 10 就是挪到车速文字的**正下方**（截图红框那一格，但会和 renderHoverInfo 的交互提示共用一行）。
     */
    private static final int RPM_LINE_OFFSET = 0;
    /** 转速文字颜色（白） */
    private static final int RPM_COLOR = 0xFFFFFFFF;
    /** 挡位颜色：与载具 HUD 主色一致 */
    private static final int GEAR_COLOR = 0xFF00FF66;

    private static boolean logged;

    @Inject(
            method = "renderSpeedInfo(Lnet/minecraft/client/gui/GuiGraphics;Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;IIFI)V",
            at = @At("TAIL"),
            require = 0,
            remap = false
    )
    private void dragonrise$renderRpm(GuiGraphics gui, VehicleEntity vehicle, int screenWidth, int screenHeight,
                                      float partialTick, int armorPlateHeight, CallbackInfo ci) {
        EngineType type = vehicle.computed().getEngineType();
        if (type != EngineType.TRACK && type != EngineType.WHEEL) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        if (font == null) {
            return;
        }

        if (!logged) {
            logged = true;
            Dragonrise_reforge.LOGGER.info("[DR-AUDIO] 转速 HUD 已挂到 VehicleHudOverlay#renderSpeedInfo");
        }

        VehicleRpm rpm = VehicleRpm.of(vehicle);
        float shown = rpm.rpmLerp(partialTick);

        // 与官方车速文字同一行、同一 y：width - 22 - armorPlateHeight
        int y = screenHeight - 22 - armorPlateHeight + RPM_LINE_OFFSET;
        String speedText = FormatTool.format0D(vehicle.getAbsoluteSpeed() * 72.0, " KM/H");
        int x = SPEED_TEXT_X + font.width(speedText) + RPM_GAP;

        String rpmText = String.format(Locale.ROOT, "%.0f RPM", shown);
        gui.drawString(font, Component.literal(rpmText), x, y, RPM_COLOR, false);

        int gearX = x + font.width(rpmText) + GEAR_GAP;
        gui.drawString(font, Component.literal(rpm.gearName()), gearX, y, GEAR_COLOR, false);
    }
}
