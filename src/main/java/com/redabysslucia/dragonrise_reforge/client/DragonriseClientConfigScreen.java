package com.redabysslucia.dragonrise_reforge.client;

import com.redabysslucia.dragonrise_reforge.config.DragonriseConfig;
import com.redabysslucia.dragonrise_reforge.util.AdvancedDriving;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 客户端设置：每行「功能名 —— 开关」。
 * 功能说明只在鼠标悬停到开关上时，显示在返回按钮上方。
 */
@OnlyIn(Dist.CLIENT)
public class DragonriseClientConfigScreen extends Screen {

    private static final int ROW_HEIGHT = 40;
    private static final int LABEL_WIDTH = 210;
    private static final int TOGGLE_WIDTH = 80;

    private final Screen parent;

    private Button advancedButton;
    private Button hardcoreButton;

    public DragonriseClientConfigScreen(Screen parent) {
        super(Component.literal("客户端设置"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int left = cx - (LABEL_WIDTH + TOGGLE_WIDTH) / 2;
        int toggleX = left + LABEL_WIDTH + 10;
        int y = this.height / 4 - 10;

        boolean locked = AdvancedDriving.forcedByServer();

        advancedButton = Button.builder(Component.literal(onOff(isAdvancedOn())), b -> {
            if (locked) {
                return;
            }
            setAdvanced(!isAdvancedOn());
        }).bounds(toggleX, y, TOGGLE_WIDTH, 20).build();
        advancedButton.active = !locked;
        addRenderableWidget(advancedButton);

        hardcoreButton = Button.builder(Component.literal(onOff(isHardcoreOn())), b -> {
            if (locked || !isAdvancedOn()) {
                return;
            }
            setHardcore(!isHardcoreOn());
        }).bounds(toggleX, y + ROW_HEIGHT, TOGGLE_WIDTH, 20).build();
        hardcoreButton.active = !locked && isAdvancedOn();
        addRenderableWidget(hardcoreButton);

        addRenderableWidget(Button.builder(Component.literal("返回"), b -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(this.parent);
            }
        }).bounds(cx - 100, this.height - 40, 200, 20).build());
    }

    // ------------------------------------------------------------------ 读写

    static int clientMode() {
        try {
            if (!DragonriseConfig.CLIENT.advancedDriving.get()) {
                return 0;
            }
            return DragonriseConfig.CLIENT.hardcoreDriving.get() ? 2 : 1;
        } catch (Exception ignored) {
            return 0;
        }
    }

    private boolean isAdvancedOn() {
        try {
            return DragonriseConfig.CLIENT.advancedDriving.get();
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isHardcoreOn() {
        try {
            return DragonriseConfig.CLIENT.hardcoreDriving.get();
        } catch (Exception ignored) {
            return false;
        }
    }

    private void setAdvanced(boolean value) {
        try {
            DragonriseConfig.CLIENT.advancedDriving.set(value);
            if (!value) {
                DragonriseConfig.CLIENT.hardcoreDriving.set(false);
            }
            DragonriseConfig.CLIENT_SPEC.save();
        } catch (Exception ignored) {
            // 配置未加载
        }
        this.rebuildWidgets();
    }

    private void setHardcore(boolean value) {
        try {
            DragonriseConfig.CLIENT.hardcoreDriving.set(value);
            DragonriseConfig.CLIENT_SPEC.save();
        } catch (Exception ignored) {
            // 配置未加载
        }
        this.rebuildWidgets();
    }

    private static String onOff(boolean on) {
        return on ? "开" : "关";
    }

    // ------------------------------------------------------------------ 绘制

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);
        int cx = this.width / 2;
        int left = cx - (LABEL_WIDTH + TOGGLE_WIDTH) / 2;
        int y = this.height / 4 - 10;

        gui.drawCenteredString(this.font, this.title, cx, y - 34, 0xFFFFFF);
        if (AdvancedDriving.forcedByServer()) {
            gui.drawCenteredString(this.font, Component.literal("服务器已强制模式，这里的开关不可改"),
                    cx, y - 18, 0xFFAA55);
        }

        gui.drawString(this.font, Component.literal("高级模式"), left, y + 6, 0xFFFFFF, false);
        gui.drawString(this.font, Component.literal("进阶模式"), left, y + ROW_HEIGHT + 6, 0xFFFFFF, false);

        super.render(gui, mouseX, mouseY, partialTick);

        // 悬停到开关上才在返回按钮上方显示说明
        if (advancedButton != null && advancedButton.isMouseOver(mouseX, mouseY)) {
            drawHint(gui, "手动换挡：Shift 升档、Ctrl 降档。",
                    "开启后会覆盖原版 Ctrl 加力与 sbw_addition 的慢速模式。");
        } else if (hardcoreButton != null && hardcoreButton.isMouseOver(mouseX, mouseY)) {
            drawHint(gui, "换挡窗口更窄、更容易拖挡熄火。",
                    "熄火扣 50% 最大血量；超过该挡最佳换挡转速会持续掉血。需要先开高级模式。");
        }
    }

    /** 说明画在返回按钮正上方。 */
    private void drawHint(GuiGraphics gui, String line1, String line2) {
        int cx = this.width / 2;
        int baseY = this.height - 40 - 8 - 20;
        gui.drawCenteredString(this.font, Component.literal(line1), cx, baseY, 0xB0B0B0);
        gui.drawCenteredString(this.font, Component.literal(line2), cx, baseY + 12, 0x808080);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}
