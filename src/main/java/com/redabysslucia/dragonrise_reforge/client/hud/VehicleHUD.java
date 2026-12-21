package com.redabysslucia.dragonrise_reforge.client.hud;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.FormatTool;
import com.redabysslucia.dragonrise_reforge.client.driving.VehicleRpm;
import com.redabysslucia.dragonrise_reforge.powertrain.AdvancedDriving;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** 绘制转速和挡位（旧 HUD 紧跟车速文字，主武器 HUD 由 LandVehicleHudMixin 调用）。渲染期间不推进状态。 */
public final class VehicleHUD {
    private static final int SPEED_TEXT_X = 85;
    private static final int RPM_GAP = 6;
    private static final int GEAR_GAP = 4;
    private static final int GEAR_COLOR = 0xFF00FF66;

    private VehicleHUD() {}

    public static void render(GuiGraphics gui, VehicleEntity vehicle, int screenHeight,
                              float partialTick, int armorPlateHeight) {
        if (!AdvancedDriving.ground(vehicle)) return;
        Font font = Minecraft.getInstance().font;
        if (font == null) return;

        int y = screenHeight - 22 - armorPlateHeight;
        String speedText = FormatTool.format0D(vehicle.getAbsoluteSpeed() * 72.0, " KM/H");
        int x = SPEED_TEXT_X + font.width(speedText) + RPM_GAP;
        renderReadout(gui, font, VehicleRpm.of(vehicle), x, y, partialTick);
    }

    /** 在指定屏幕坐标绘制「转速 + 挡位」，转速按换挡红线着色，挡位固定绿色。 */
    public static void renderReadout(GuiGraphics gui, VehicleEntity vehicle, int x, int y, float partialTick) {
        if (!AdvancedDriving.ground(vehicle)) return;
        Font font = Minecraft.getInstance().font;
        if (font == null) return;
        renderReadout(gui, font, VehicleRpm.of(vehicle), x, y, partialTick);
    }

    private static void renderReadout(GuiGraphics gui, Font font, VehicleRpm rpm, int x, int y, float partialTick) {
        float shown = rpm.rpmLerp(partialTick);
        String rpmText = String.format(Locale.ROOT, "%.0f RPM", shown);
        int color = RpmWarning.color(rpm.slot(), shown, rpm.shiftRpm());
        gui.drawString(font, Component.literal(rpmText), x, y, color, false);
        int gearX = x + font.width(rpmText) + GEAR_GAP;
        gui.drawString(font, Component.literal(rpm.gearName()), gearX, y, GEAR_COLOR, false);
    }
}
