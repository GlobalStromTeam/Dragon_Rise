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
 * Dragon Rise 的配置界面。
 *
 * <p>Forge 1.20.1 只提供 {@code ConfigScreenHandler.ConfigScreenFactory} 这个扩展点，
 * **不会**自动生成配置 GUI —— 不注册工厂，"Mod 列表 → 配置"按钮就是灰的。
 *
 * <p>界面里只有两项：
 * <ul>
 *   <li>客户端的「载具操作高级模式」开关（可点，改动立即写进 client.toml）；</li>
 *   <li>服务端的「高级模式策略」只读展示（管理员改 serverconfig 文件，客户端只读同步值）。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public class DragonriseConfigScreen extends Screen {

    private final Screen parent;

    public DragonriseConfigScreen(Screen parent) {
        super(Component.literal("Dragon Rise 配置"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = this.height / 4;

        Button toggle = Button.builder(advancedLabel(), b -> {
            if (AdvancedDriving.forcedByServer()) {
                return;   // 被服务器强制时客户端改不动
            }
            DragonriseConfig.CLIENT.advancedDriving.set(!isClientAdvancedOn());
            DragonriseConfig.CLIENT_SPEC.save();
            b.setMessage(advancedLabel());
        }).bounds(cx - 150, y, 300, 20).build();
        toggle.active = !AdvancedDriving.forcedByServer();
        addRenderableWidget(toggle);

        Button hardcore = Button.builder(hardcoreLabel(), b -> {
            if (AdvancedDriving.forcedByServer()) {
                return;
            }
            DragonriseConfig.CLIENT.hardcoreDriving.set(!isHardcoreOn());
            DragonriseConfig.CLIENT_SPEC.save();
            b.setMessage(hardcoreLabel());
        }).bounds(cx - 150, y + 26, 300, 20).build();
        hardcore.active = !AdvancedDriving.forcedByServer();
        addRenderableWidget(hardcore);

        addRenderableWidget(Button.builder(Component.literal("完成"), b -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(this.parent);
            }
        }).bounds(cx - 100, this.height - 40, 200, 20).build());
    }

    private boolean isClientAdvancedOn() {
        try {
            return DragonriseConfig.CLIENT.advancedDriving.get();
        } catch (Exception ignored) {
            return false;
        }
    }

    private Component advancedLabel() {
        String state = isClientAdvancedOn() ? "开" : "关";
        String hint = AdvancedDriving.forcedByServer() ? "（服务器已强制，客户端不可改）" : "";
        return Component.literal("载具操作高级模式（手动换挡）：" + state + hint);
    }

    private boolean isHardcoreOn() {
        try {
            return DragonriseConfig.CLIENT.hardcoreDriving.get();
        } catch (Exception ignored) {
            return false;
        }
    }

    private Component hardcoreLabel() {
        String state = isHardcoreOn() ? "开" : "关";
        String hint = AdvancedDriving.forcedByServer() ? "（服务器已强制）" : "";
        return Component.literal("└ 进阶模式（更严换挡 + 发动机磨损）：" + state + hint);
    }

    private Component policyLabel() {
        String policy;
        try {
            policy = DragonriseConfig.SERVER.advancedModePolicy.get().name();
        } catch (Exception ignored) {
            policy = "AUTO";
        }
        String effective = AdvancedDriving.isActive() ? "生效中" : "未生效";
        return Component.literal("服务器策略：" + policy + "（只读，改 serverconfig 文件） · 当前" + effective);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);
        int cx = this.width / 2;
        int y = this.height / 4;
        gui.drawCenteredString(this.font, this.title, cx, y - 44, 0xFFFFFF);
        gui.drawCenteredString(this.font,
                Component.literal("Shift 升档 / Ctrl 降档"),
                cx, y - 26, 0xA0A0A0);
        gui.drawCenteredString(this.font,
                Component.literal("开启后会覆盖原版 Ctrl 加力与 sbw_addition 的慢速模式"),
                cx, y - 14, 0x808080);
        super.render(gui, mouseX, mouseY, partialTick);
        gui.drawCenteredString(this.font, policyLabel(), cx, y + 62, 0xC0C0C0);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}
