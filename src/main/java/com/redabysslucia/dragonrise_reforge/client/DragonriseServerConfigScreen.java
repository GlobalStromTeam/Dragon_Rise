package com.redabysslucia.dragonrise_reforge.client;

import com.redabysslucia.dragonrise_reforge.config.DragonriseConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 服务端设置：一行「强制模式 —— 四态开关」，下方跟介绍。
 *
 * <p>AUTO → FORCE_ON → FORCE_HARDCORE → FORCE_OFF 循环。
 * 联机时按钮置灰（serverconfig 归服务端），单机存档可改。
 */
@OnlyIn(Dist.CLIENT)
public class DragonriseServerConfigScreen extends Screen {

    private static final int LABEL_WIDTH = 190;
    private static final int TOGGLE_WIDTH = 150;

    private final Screen parent;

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

        Button policy = Button.builder(Component.literal(policyName()), b -> {
            if (!canEdit()) {
                return;
            }
            cyclePolicy();
            b.setMessage(Component.literal(policyName()));
        }).bounds(toggleX, y, TOGGLE_WIDTH, 20).build();
        policy.active = canEdit();
        addRenderableWidget(policy);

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
        gui.drawString(this.font, Component.literal("自动 = 完全听玩家自己的客户端设置"), left, y + 22, 0x909090, false);
        gui.drawString(this.font, Component.literal("强制高级 / 强制进阶 / 强制关闭 = 覆盖所有玩家，客户端开关置灰"),
                left, y + 34, 0x707070, false);
        gui.drawString(this.font, Component.literal("文件：serverconfig/dragonrise_reforge-server.toml"),
                left, y + 52, 0x606060, false);

        super.render(gui, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}
