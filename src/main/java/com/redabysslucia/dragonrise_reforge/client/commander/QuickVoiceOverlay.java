package com.redabysslucia.dragonrise_reforge.client.commander;

import com.redabysslucia.dragonrise_reforge.commander.QuickVoiceChoice;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

import java.util.List;

/**
 * 快捷口令的 HUD 叠层：屏幕左侧一列"序号 + 名称"，<b>除此之外什么都没有</b>。
 *
 * <p>按需求刻意去掉了：外框、面板底色、标题栏、底部操作提示、右侧方位/距离读数、
 * 鼠标悬停高亮。所以看起来就是几行字贴在画面上——不挡视野，也不像一块"界面"。</p>
 *
 * <p>因为不是 {@code Screen}，打开时原版不会释放鼠标：视角照常可以转，
 * 选择只能靠数字键（见 {@link QuickVoiceClient}），鼠标点击不参与。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class QuickVoiceOverlay implements IGuiOverlay {

    /** 面板离屏幕左边缘的距离 */
    private static final int EDGE_MARGIN = 8;
    /** 条目行高 */
    private static final int ROW_HEIGHT = 14;
    /** 数字与名字之间的间距 */
    private static final int NUMBER_GAP = 14;
    /** 文字在行内的竖直偏移 */
    private static final int TEXT_OFFSET = 3;
    /** 条目名字颜色 */
    private static final int COLOR_ENTRY = 0xFFEEEEEE;
    /** 条目序号颜色 */
    private static final int COLOR_NUMBER = 0xFFFFC85C;

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int width, int height) {
        if (!QuickVoiceMenu.isOpen()) {
            return;
        }
        List<? extends QuickVoiceChoice> choices = QuickVoiceMenu.choices();
        if (choices.isEmpty()) {
            // 空组（X / C 预留）不画任何东西，连一行"暂未开放"都不留
            return;
        }
        int rowsTop = (height - choices.size() * ROW_HEIGHT) / 2;
        for (int i = 0; i < choices.size(); i++) {
            int rowTop = rowsTop + i * ROW_HEIGHT;
            graphics.drawString(gui.getFont(), String.valueOf(i + 1),
                    EDGE_MARGIN, rowTop + TEXT_OFFSET, COLOR_NUMBER, false);
            graphics.drawString(gui.getFont(),
                    Component.translatable(choices.get(i).nameKey()),
                    EDGE_MARGIN + NUMBER_GAP, rowTop + TEXT_OFFSET, COLOR_ENTRY, false);
        }
    }
}
