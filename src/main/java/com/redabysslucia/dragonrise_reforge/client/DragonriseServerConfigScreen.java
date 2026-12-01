package com.redabysslucia.dragonrise_reforge.client;

import com.redabysslucia.dragonrise_reforge.config.DragonriseConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 服务端设置：管理员决定是否强制覆盖玩家的客户端选择。
 *
 * <p>四态循环：AUTO → FORCE_ON → FORCE_HARDCORE → FORCE_OFF。
 * 联机时按钮置灰（serverconfig 归服务端），单机存档可改。
 */
@OnlyIn(Dist.CLIENT)
public class DragonriseServerConfigScreen extends Screen {

    private final Screen parent;

    public DragonriseServerConfigScreen(Screen parent) {
        super(Component.literal("服务端设置"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = this.height / 4 + 10;

        Button policy = Button.builder(Component.literal(policyLabel()), b -> {
            if (!canEdit()) {
                return;
            }
            cyclePolicy();
            b.setMessage(Component.literal(policyLabel()));
        }).bounds(cx - 150, y, 300, 20).build();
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
            // 联机时只读
        }
    }

    /** 单机存档（本地即管理员）才能改。 */
    private boolean canEdit() {
        return this.minecraft != null && this.minecraft.hasSingleplayerServer();
    }

    private String policyLabel() {
        String state;
        switch (policy()) {
            case FORCE_ON -> state = "强制高级（覆盖玩家设置）";
            case FORCE_HARDCORE -> state = "强制进阶（覆盖玩家设置）";
            case FORCE_OFF -> state = "强制关闭（覆盖玩家设置）";
            default -> state = "自动（听玩家自己的客户端设置）";
        }
        String hint = canEdit() ? "  (点击切换)" : "  [联机时由服务器管理员在 serverconfig 设置]";
        return "服务端策略：" + state + hint;
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);
        int cx = this.width / 2;
        int y = this.height / 4;
        gui.drawCenteredString(this.font, this.title, cx, y - 30, 0xFFFFFF);
        gui.drawCenteredString(this.font,
                Component.literal("服务端策略优先级最高，会覆盖所有玩家的客户端选择"),
                cx, y + 46, 0xA0A0A0);
        gui.drawCenteredString(this.font,
                Component.literal("文件：serverconfig/dragonrise_reforge-server.toml"),
                cx, y + 62, 0x808080);
        super.render(gui, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}
