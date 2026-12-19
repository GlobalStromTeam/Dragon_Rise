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

/** 紧跟 SBW 的车速文字绘制转速和挡位，渲染期间不推进状态。 */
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

        VehicleRpm rpm = VehicleRpm.of(vehicle);
        float shown = rpm.rpmLerp(partialTick);
        int y = screenHeight - 22 - armorPlateHeight;
        String speedText = FormatTool.format0D(vehicle.getAbsoluteSpeed() * 72.0, " KM/H");
        int x = SPEED_TEXT_X + font.width(speedText) + RPM_GAP;
        String rpmText = String.format(Locale.ROOT, "%.0f RPM", shown);
        int color = RpmWarning.color(rpm.slot(), shown, rpm.shiftRpm());
        gui.drawString(font, Component.literal(rpmText), x, y, color, false);
        int gearX = x + font.width(rpmText) + GEAR_GAP;
        gui.drawString(font, Component.literal(rpm.gearName()), gearX, y, GEAR_COLOR, false);
    }
}
