package com.redabysslucia.dragonrise_reforge.client;

import com.redabysslucia.dragonrise_reforge.util.AdvancedDriving;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** 配置入口：垂直排列「客户端设置」「服务端设置」两个入口。 */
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

        addRenderableWidget(Button.builder(Component.literal("客户端设置"), b -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(new DragonriseClientConfigScreen(this));
            }
        }).bounds(cx - 100, y + 10, 200, 20).build());

        addRenderableWidget(Button.builder(Component.literal("服务端设置"), b -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(new DragonriseServerConfigScreen(this));
            }
        }).bounds(cx - 100, y + 36, 200, 20).build());

        addRenderableWidget(Button.builder(Component.literal("完成"), b -> {
            if (this.minecraft != null) {
                this.minecraft.setScreen(this.parent);
            }
        }).bounds(cx - 100, this.height - 40, 200, 20).build());
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gui);
        int cx = this.width / 2;
        int y = this.height / 4;
        gui.drawCenteredString(this.font, this.title, cx, y - 30, 0xFFFFFF);
        gui.drawCenteredString(this.font,
                Component.literal("客户端 = 你自己怎么开　服务端 = 管理员是否强制所有人"),
                cx, y - 12, 0xA0A0A0);

        String clientState = switch (DragonriseClientConfigScreen.clientMode()) {
            case 2 -> "进阶";
            case 1 -> "高级";
            default -> "关闭";
        };
        gui.drawCenteredString(this.font,
                Component.literal("当前：客户端 " + clientState + "　·　服务端 " + DragonriseServerConfigScreen.policyName()
                        + (AdvancedDriving.isActive() ? "　（生效中）" : "　（未生效）")),
                cx, y + 72, 0xC0C0C0);

        super.render(gui, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}
