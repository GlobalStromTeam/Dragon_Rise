package com.redabysslucia.dragonrise_reforge.client;

import com.redabysslucia.dragonrise_reforge.config.DragonriseConfig;
import com.redabysslucia.dragonrise_reforge.config.DragonriseConfig.NightVisionColor;
import com.redabysslucia.dragonrise_reforge.init.ModKeyMappings;
import com.redabysslucia.dragonrise_reforge.powertrain.AdvancedDriving;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 客户端设置：驾驶模式、转向设置和载具夜视颜色。
 *
 * <p>三态循环：自动 → 高级 → 进阶 → 自动。
 * <ul>
 *   <li><b>自动</b>：原版 SBW 自动换挡；</li>
 *   <li><b>高级</b>：手动换挡（Shift 升 / Ctrl 降），覆盖原版 Ctrl 加力与 addon 慢速；</li>
 *   <li><b>进阶</b>：在高级之上，换挡窗口更窄、熄火与超转会磨损发动机。</li>
 * </ul>
 * 说明只在鼠标悬停到开关上时，显示在返回按钮上方。
 */
@OnlyIn(Dist.CLIENT)
public class DragonriseClientConfigScreen extends Screen {

    private static final int LABEL_WIDTH = 210;
    private static final int TOGGLE_WIDTH = 100;

    private final Screen parent;
    private static final int ROW_HEIGHT = 40;

    private Button modeButton;
    private Button steerLimitButton;
    private CycleButton<NightVisionColor> nightVisionButton;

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

        modeButton = Button.builder(Component.literal(modeName()), b -> {
            if (AdvancedDriving.forcedByServer()) {
                return;
            }
            cycleMode();
            b.setMessage(Component.literal(modeName()));
        }).bounds(toggleX, y, TOGGLE_WIDTH, 20).build();
        modeButton.active = !AdvancedDriving.forcedByServer();
        addRenderableWidget(modeButton);

        steerLimitButton = Button.builder(Component.literal(steerModeName()), b -> {
            if (AdvancedDriving.steerForcedByServer()) {
                return;
            }
            setSteerLimit(!isSteerLimitOn());
            b.setMessage(Component.literal(steerModeName()));
        }).bounds(toggleX, y + ROW_HEIGHT, TOGGLE_WIDTH, 20).build();
        steerLimitButton.active = !AdvancedDriving.steerForcedByServer();
        addRenderableWidget(steerLimitButton);

        nightVisionButton = addRenderableWidget(CycleButton.builder(VehicleNightVision::colorName)
                .withValues(NightVisionColor.values())
                .withInitialValue(DragonriseConfig.CLIENT.nightVisionColor.get())
                .displayOnlyValue()
                .create(toggleX, y + 2 * ROW_HEIGHT, TOGGLE_WIDTH, 20,
                        Component.translatable("dragonrise_reforge.night_vision.color"), (button, color) -> {
                            DragonriseConfig.CLIENT.nightVisionColor.set(color);
                            DragonriseConfig.CLIENT_SPEC.save();
                        }));

        addRenderableWidget(Button.builder(Component.literal("返回"), b -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(this.parent);
            }
        }).bounds(cx - 100, this.height - 40, 200, 20).build());
    }

    // ------------------------------------------------------------------ 读写

    /** 0 = 简单，1 = 高级（手动换挡），2 = 进阶（手动换挡 + 磨损） */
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

    static String modeName() {
        return switch (clientMode()) {
            case 2 -> "进阶";
            case 1 -> "高级";
            default -> "简单";
        };
    }

    private static boolean isSteerLimitOn() {
        try {
            return DragonriseConfig.CLIENT.highSpeedSteerLimit.get();
        } catch (Exception ignored) {
            return false;
        }
    }

    private void setSteerLimit(boolean value) {
        try {
            DragonriseConfig.CLIENT.highSpeedSteerLimit.set(value);
            DragonriseConfig.CLIENT_SPEC.save();
        } catch (Exception ignored) {
            // 配置未加载
        }
    }

    /** 转向设置只有两档：普通（原版舵角）/ 进阶（高速受限）。 */
    private static String steerModeName() {
        return isSteerLimitOn() ? "进阶" : "普通";
    }

    private void cycleMode() {
        int next = (clientMode() + 1) % 3;      // 简单 → 高级 → 进阶 → 简单
        try {
            DragonriseConfig.CLIENT.advancedDriving.set(next >= 1);
            DragonriseConfig.CLIENT.hardcoreDriving.set(next == 2);
            DragonriseConfig.CLIENT_SPEC.save();
        } catch (Exception ignored) {
            // 配置未加载
        }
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
            gui.drawCenteredString(this.font, Component.literal("服务器已强制换挡模式，驾驶模式开关不可改"),
                    cx, y - 18, 0xFFAA55);
        } else if (AdvancedDriving.steerForcedByServer()) {
            gui.drawCenteredString(this.font, Component.literal("服务器已强制转向设置，转向开关不可改"),
                    cx, y - 18, 0xFFAA55);
        }

        gui.drawString(this.font, Component.literal("驾驶模式"), left, y + 6, 0xFFFFFF, false);
        gui.drawString(this.font, Component.literal("转向设置"), left, y + ROW_HEIGHT + 6, 0xFFFFFF, false);
        gui.drawString(this.font, Component.translatable("dragonrise_reforge.night_vision.color"),
                left, y + 2 * ROW_HEIGHT + 6, 0xFFFFFF, false);

        super.render(gui, mouseX, mouseY, partialTick);

        if (nightVisionButton.isHoveredOrFocused()) {
            drawHint(gui, Component.translatable("dragonrise_reforge.night_vision.hint",
                            ModKeyMappings.NIGHT_VISION.getKeybind().getTranslatedKeyMessage()).getString(),
                    Component.translatable("dragonrise_reforge.night_vision.loiter_hint").getString());
        } else if (steerLimitButton != null && steerLimitButton.isMouseOver(mouseX, mouseY)) {
            if (isSteerLimitOn()) {
                drawHint(gui,
                        "进阶：轮式载具高速时舵角收窄 —— 0 km/h 满舵 0.9 rad，72 km/h 以上只剩 0.12 rad。",
                        "低速比原版更灵活，高速一把打不死方向；履带车不受影响。");
            } else {
                drawHint(gui,
                        "普通：原版舵角，任何车速都是 0.6 rad 满舵。",
                        "切换到进阶后轮式载具才会受高速转向限制。");
            }
        } else if (modeButton != null && modeButton.isMouseOver(mouseX, mouseY)) {
            switch (clientMode()) {
                case 2 -> drawHint(gui,
                        "进阶：手动换挡（Shift 升 / Ctrl 降），换挡更严、会拖挡熄火。",
                        "带载熄火扣 50% 耐久，持续高转或超转也会损伤发动机。");
                case 1 -> drawHint(gui,
                        "高级：手动换挡（Shift 升 / Ctrl 降），不磨损发动机。",
                        "开启后会覆盖原版 Ctrl 加力与 sbw_addition 的慢速模式。");
                default -> drawHint(gui,
                        "简单：按车速自动换挡，上坡时自动降挡。",
                        "Ctrl 加力、Shift 慢速模式照常可用。");
            }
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
