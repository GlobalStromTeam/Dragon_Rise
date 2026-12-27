package com.redabysslucia.dragonrise_reforge.client.hud;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.client.driving.VehicleRpm;
import com.redabysslucia.dragonrise_reforge.powertrain.AdvancedDriving;
import com.redabysslucia.dragonrise_reforge.powertrain.Transmission;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.Locale;

/** 车速面板和主武器 HUD 共用同一份转速、挡位和告警颜色。 */
public final class VehicleHUD {
    private static final String RPM_ROW = "dragonrise-rpm";
    private static final int GEAR_GAP = 4;
    private static final int GEAR_COLOR = 0xFF00FF66;

    private VehicleHUD() {}

    public static void updateDrivingPanel(Document document, Player player, VehicleEntity vehicle) {
        Element row = document.getElementById(RPM_ROW);
        if (player != vehicle.getFirstPassenger() || !AdvancedDriving.ground(vehicle)) {
            if (row != null) row.remove();
            return;
        }
        // 随 SBW 的车速栏一起缩放、避让护甲条。换座和资源重载后以当前文档为准。
        if (row == null) {
            Element driving = document.getElementById("driving");
            if (driving == null || driving.parentElement == null) return;
            row = document.createElement("div");
            row.setAttribute("id", RPM_ROW);
            row.setClassName("panel strip");
            row.setInlineStyleProperty("font-size", "12px");
            row.setInnerHTML("<span></span><div class=\"group\"><span></span><span></span></div>");
            // 预留倒挡 R1 / R2 的宽度，换挡时 MT / AT 保持在同一位置。
            Element selector = row.getLastElementChild();
            selector.setInlineStyleProperty("width", "36px");
            selector.setInlineStyleProperty("justify-content", "space-between");
            selector.setInlineStyleProperty("color", cssColor(GEAR_COLOR));
            driving.parentElement.insertBefore(row, driving);
        }
        VehicleRpm rpm = VehicleRpm.of(vehicle);
        float shown = rpm.rpm();
        Element value = row.getFirstElementChild();
        Element selector = row.getLastElementChild();
        Element type = selector.getFirstElementChild();
        Element gear = selector.getLastElementChild();
        String text = Math.round(shown) + " RPM";
        if (!text.equals(value.getTextContent())) value.setTextContent(text);
        String label = Transmission.typeOf(vehicle).name();
        if (!label.equals(type.getTextContent())) type.setTextContent(label);
        if (!rpm.gearName().equals(gear.getTextContent())) gear.setTextContent(rpm.gearName());
        String color = cssColor(RpmWarning.color(rpm.slot(), shown, rpm.shiftRpm()));
        if (!color.equals(value.getInlineStylePropertyValue("color"))) value.setInlineStyleProperty("color", color);
    }

    private static String cssColor(int argb) {
        return String.format(Locale.ROOT, "#%06x", argb & 0xFFFFFF);
    }

    /** 在指定屏幕坐标绘制「转速 + 挡位」，转速按换挡红线着色，挡位固定绿色。 */
    public static void renderReadout(GuiGraphics gui, VehicleEntity vehicle, int x, int y, float partialTick) {
        if (!AdvancedDriving.ground(vehicle)) return;
        Font font = Minecraft.getInstance().font;
        if (font == null) return;
        VehicleRpm rpm = VehicleRpm.of(vehicle);
        float shown = rpm.rpm();
        String rpmText = Math.round(shown) + " RPM";
        int color = RpmWarning.color(rpm.slot(), shown, rpm.shiftRpm());
        gui.drawString(font, Component.literal(rpmText), x, y, color, false);
        int gearX = x + font.width(rpmText) + GEAR_GAP;
        gui.drawString(font, Component.literal(rpm.gearName()), gearX, y, GEAR_COLOR, false);
    }
}
