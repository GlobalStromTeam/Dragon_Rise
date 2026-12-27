package com.redabysslucia.dragonrise_reforge.client;

import com.redabysslucia.dragonrise_reforge.config.DragonriseConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 服务端设置：两条独立策略。
 *
 * <ul>
 *   <li><b>换挡模式</b>：关闭 → 自动 → 高级 → 进阶（四态）；</li>
 *   <li><b>转向设置</b>：关闭 → 简单 → 进阶（三态）。</li>
 * </ul>
 * 联机时按钮置灰（serverconfig 归服务端），单机存档可改。
 */
@OnlyIn(Dist.CLIENT)
public class DragonriseServerConfigScreen extends Screen {

    private static final int LABEL_WIDTH = 210;
    private static final int TOGGLE_WIDTH = 120;
    private static final int ROW_HEIGHT = 40;

    private final Screen parent;
    private Button gearButton;
    private Button steerButton;

    public DragonriseServerConfigScreen(Screen parent) {
        super(Component.literal("服务端设置"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int left = cx - (LABEL_WIDTH + TOGGLE_WIDTH) / 2;
        int toggleX = left + LABEL_WIDTH + 10;
        int y = this.height / 4 - 10;

        gearButton = Button.builder(Component.literal(gearPolicyName()), b -> {
            if (!canEdit()) {
                return;
            }
            cycleGearPolicy();
            b.setMessage(Component.literal(gearPolicyName()));
        }).bounds(toggleX, y, TOGGLE_WIDTH, 20).build();
        gearButton.active = canEdit();
        addRenderableWidget(gearButton);

        steerButton = Button.builder(Component.literal(steerPolicyName()), b -> {
            if (!canEdit()) {
                return;
            }
            cycleSteerPolicy();
            b.setMessage(Component.literal(steerPolicyName()));
        }).bounds(toggleX, y + ROW_HEIGHT, TOGGLE_WIDTH, 20).build();
        steerButton.active = canEdit();
        addRenderableWidget(steerButton);

        addRenderableWidget(Button.builder(Component.literal("返回"), b -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(this.parent);
            }
        }).bounds(cx - 100, this.height - 40, 200, 20).build());
    }

    // ------------------------------------------------------------------ 换挡策略

    static DragonriseConfig.AdvancedModePolicy gearPolicy() {
        try {
            return DragonriseConfig.SERVER.advancedModePolicy.get();
        } catch (Exception ignored) {
            return DragonriseConfig.AdvancedModePolicy.AUTO;
        }
    }

    static String gearPolicyName() {
        return switch (gearPolicy()) {
            case FORCE_ON -> "高级";
            case FORCE_HARDCORE -> "进阶";
            case FORCE_OFF -> "关闭";
            default -> "自动";
        };
    }

    /** 关闭 → 自动 → 高级 → 进阶 → 关闭 */
    private void cycleGearPolicy() {
        DragonriseConfig.AdvancedModePolicy next = switch (gearPolicy()) {
            case FORCE_OFF -> DragonriseConfig.AdvancedModePolicy.AUTO;
            case AUTO -> DragonriseConfig.AdvancedModePolicy.FORCE_ON;
            case FORCE_ON -> DragonriseConfig.AdvancedModePolicy.FORCE_HARDCORE;
            case FORCE_HARDCORE -> DragonriseConfig.AdvancedModePolicy.FORCE_OFF;
        };
        try {
            DragonriseConfig.SERVER.advancedModePolicy.set(next);
            DragonriseConfig.SERVER_SPEC.save();
        } catch (Exception ignored) {
            // 联机只读
        }
    }

    // ------------------------------------------------------------------ 转向策略

    static DragonriseConfig.SteerModePolicy steerPolicy() {
        try {
            return DragonriseConfig.SERVER.steerModePolicy.get();
        } catch (Exception ignored) {
            return DragonriseConfig.SteerModePolicy.CLIENT;
        }
    }

    static String steerPolicyName() {
        return switch (steerPolicy()) {
            case FORCE_NORMAL -> "简单";
            case FORCE_ADVANCED -> "进阶";
            default -> "关闭";
        };
    }

    /** 关闭 → 简单 → 进阶 → 关闭 */
    private void cycleSteerPolicy() {
        DragonriseConfig.SteerModePolicy next = switch (steerPolicy()) {
            case CLIENT -> DragonriseConfig.SteerModePolicy.FORCE_NORMAL;
            case FORCE_NORMAL -> DragonriseConfig.SteerModePolicy.FORCE_ADVANCED;
            case FORCE_ADVANCED -> DragonriseConfig.SteerModePolicy.CLIENT;
        };
        try {
            DragonriseConfig.SERVER.steerModePolicy.set(next);
            DragonriseConfig.SERVER_SPEC.save();
        } catch (Exception ignored) {
            // 联机只读
        }
    }

    /** 入口页摘要用。 */
    static String policyName() {
        return gearPolicyName();
    }

    private boolean canEdit() {
        return this.minecraft != null && this.minecraft.hasSingleplayerServer();
    }

    // ------------------------------------------------------------------ 绘制

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);
        int cx = this.width / 2;
        int left = cx - (LABEL_WIDTH + TOGGLE_WIDTH) / 2;
        int y = this.height / 4 - 10;

        gui.drawCenteredString(this.font, this.title, cx, y - 34, 0xFFFFFF);
        if (!canEdit()) {
            gui.drawCenteredString(this.font, Component.literal("联机时由服务器管理员在 serverconfig 里设置"),
                    cx, y - 18, 0xFFAA55);
        }

        gui.drawString(this.font, Component.literal("换挡模式"), left, y + 6, 0xFFFFFF, false);
        gui.drawString(this.font, Component.literal("转向设置"), left, y + ROW_HEIGHT + 6, 0xFFFFFF, false);

        super.render(gui, mouseX, mouseY, partialTick);

        if (gearButton != null && gearButton.isMouseOver(mouseX, mouseY)) {
            drawHint(gui, gearHint()[0], gearHint()[1]);
        } else if (steerButton != null && steerButton.isMouseOver(mouseX, mouseY)) {
            drawHint(gui, steerHint()[0], steerHint()[1]);
        }
    }

    private String[] gearHint() {
        return switch (gearPolicy()) {
            case FORCE_ON -> new String[]{
                    "高级驾驶时，MT 手动换挡，AT 自动换挡，发动机无磨损。",
                    "覆盖玩家设置，客户端驾驶模式开关置灰。"};
            case FORCE_HARDCORE -> new String[]{
                    "进阶驾驶时，MT 手动换挡并有发动机磨损，AT 自动换挡。",
                    "覆盖玩家设置，客户端驾驶模式开关置灰。"};
            case FORCE_OFF -> new String[]{
                    "关闭：所有人用原版自动换挡，禁止手动挡。",
                    "覆盖玩家设置，客户端驾驶模式开关置灰。"};
            default -> new String[]{
                    "自动：完全听玩家自己的客户端设置（简单 / 高级 / 进阶）。",
                    "不覆盖任何人的选择。"};
        };
    }

    private String[] steerHint() {
        return switch (steerPolicy()) {
            case FORCE_NORMAL -> new String[]{
                    "简单：所有人强制原版舵角（0.6 rad，任何车速）。",
                    "覆盖玩家设置，客户端转向开关置灰。"};
            case FORCE_ADVANCED -> new String[]{
                    "进阶：所有人强制高速转向限制（72 km/h 以上只剩 0.12 rad）。",
                    "覆盖玩家设置，客户端转向开关置灰。"};
            default -> new String[]{
                    "关闭：听玩家自己的客户端转向设置（普通 / 进阶）。",
                    "不覆盖任何人的选择。"};
        };
    }

    private void drawHint(GuiGraphics gui, String line1, String line2) {
        int cx = this.width / 2;
        int baseY = this.height - 40 - 8 - 20;
        gui.drawCenteredString(this.font, Component.literal(line1), cx, baseY, 0xB0B0B0);
        gui.drawCenteredString(this.font, Component.literal(line2), cx, baseY + 12, 0x808080);
        gui.drawCenteredString(this.font,
                Component.literal("文件：serverconfig/dragonrise_reforge-server.toml"),
                cx, baseY + 24, 0x606060);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}
