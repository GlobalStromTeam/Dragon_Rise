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
 * 客户端设置：玩家自己选驾驶模式。
 *
 * <p>三态循环：关闭（自动挡）→ 高级（手动换挡）→ 进阶（手动换挡 + 发动机磨损）。
 * 服务端设了 {@code FORCE_*} 时按钮置灰。
 */
@OnlyIn(Dist.CLIENT)
public class DragonriseClientConfigScreen extends Screen {

    private final Screen parent;

    public DragonriseClientConfigScreen(Screen parent) {
        super(Component.literal("客户端设置"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = this.height / 4 + 10;

        Button mode = Button.builder(Component.literal(modeLabel()), b -> {
            if (AdvancedDriving.forcedByServer()) {
                return;
            }
            cycleMode();
            b.setMessage(Component.literal(modeLabel()));
        }).bounds(cx - 150, y, 300, 20).build();
        mode.active = !AdvancedDriving.forcedByServer();
        addRenderableWidget(mode);

        addRenderableWidget(Button.builder(Component.literal("返回"), b -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(this.parent);
            }
        }).bounds(cx - 100, this.height - 40, 200, 20).build());
    }

    /** 0 = 关闭，1 = 高级，2 = 进阶 */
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

    private void cycleMode() {
        int next = (clientMode() + 1) % 3;
        try {
            DragonriseConfig.CLIENT.advancedDriving.set(next >= 1);
            DragonriseConfig.CLIENT.hardcoreDriving.set(next == 2);
            DragonriseConfig.CLIENT_SPEC.save();
        } catch (Exception ignored) {
            // 配置未加载时忽略
        }
    }

    private String modeLabel() {
        String state;
        int mode = clientMode();
        if (mode == 2) {
            state = "进阶（手动换挡 + 发动机磨损）";
        } else if (mode == 1) {
            state = "高级（手动换挡）";
        } else {
            state = "关闭（自动挡）";
        }
        String hint = AdvancedDriving.forcedByServer() ? "  [服务器已强制]" : "  (点击切换)";
        return "驾驶模式：" + state + hint;
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);
        int cx = this.width / 2;
        int y = this.height / 4;
        gui.drawCenteredString(this.font, this.title, cx, y - 30, 0xFFFFFF);
        gui.drawCenteredString(this.font,
                Component.literal("Shift 升档 / Ctrl 降档；开启后覆盖原版 Ctrl 加力与 sbw_addition 慢速"),
                cx, y + 46, 0xA0A0A0);
        gui.drawCenteredString(this.font,
                Component.literal("当前生效：" + (AdvancedDriving.isActive() ? "是" : "否")),
                cx, y + 62, 0xC0C0C0);
        super.render(gui, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}
