package com.redabysslucia.dragonrise_reforge.client;

import com.redabysslucia.dragonrise_reforge.config.DragonriseConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 服务端设置：一行「强制模式 —— 开关」。
 * 说明只在鼠标悬停到开关上时，显示在返回按钮上方。
 */
@OnlyIn(Dist.CLIENT)
public class DragonriseServerConfigScreen extends Screen {

    private static final int LABEL_WIDTH = 210;
    private static final int TOGGLE_WIDTH = 160;

    private final Screen parent;
    private Button policyButton;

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

        policyButton = Button.builder(Component.literal(policyName()), b -> {
            if (!canEdit()) {
                return;
            }
            cyclePolicy();
            b.setMessage(Component.literal(policyName()));
        }).bounds(toggleX, y, TOGGLE_WIDTH, 20).build();
        policyButton.active = canEdit();
        addRenderableWidget(policyButton);

        addRenderableWidget(Button.builder(Component.literal("返回"), b -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(this.parent);
            }
        }).bounds(cx - 100, this.height - 40, 200, 20).build());
    }

    static DragonriseConfig.AdvancedModePolicy policy() {
        try {
            return DragonriseConfig.SERVER.advancedModePolicy.get();
        } catch (Exception ignored) {
            return DragonriseConfig.AdvancedModePolicy.AUTO;
        }
    }

    static String policyName() {
        return switch (policy()) {
            case FORCE_ON -> "强制高级";
            case FORCE_HARDCORE -> "强制进阶";
            case FORCE_OFF -> "强制关闭";
            default -> "自动";
        };
    }

    private void cyclePolicy() {
        DragonriseConfig.AdvancedModePolicy[] all = DragonriseConfig.AdvancedModePolicy.values();
        int next = (policy().ordinal() + 1) % all.length;
        try {
            DragonriseConfig.SERVER.advancedModePolicy.set(all[next]);
            DragonriseConfig.SERVER_SPEC.save();
        } catch (Exception ignored) {
            // 联机只读
        }
    }

    private boolean canEdit() {
        return this.minecraft != null && this.minecraft.hasSingleplayerServer();
    }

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

        gui.drawString(this.font, Component.literal("强制模式"), left, y + 6, 0xFFFFFF, false);

        super.render(gui, mouseX, mouseY, partialTick);

        if (policyButton != null && policyButton.isMouseOver(mouseX, mouseY)) {
            drawHint(gui, "自动 = 完全听玩家自己的客户端设置",
                    "强制高级 / 强制进阶 / 强制关闭 = 覆盖所有玩家，客户端开关置灰");
        }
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
