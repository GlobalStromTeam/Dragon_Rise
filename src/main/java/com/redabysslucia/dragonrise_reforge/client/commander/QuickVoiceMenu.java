package com.redabysslucia.dragonrise_reforge.client.commander;

import com.redabysslucia.dragonrise_reforge.commander.AttackAmmo;
import com.redabysslucia.dragonrise_reforge.commander.AttackResult;
import com.redabysslucia.dragonrise_reforge.commander.AttackTarget;
import com.redabysslucia.dragonrise_reforge.commander.QuickVoiceChoice;
import com.redabysslucia.dragonrise_reforge.commander.QuickVoiceGroup;
// import com.redabysslucia.dragonrise_reforge.commander.QuickVoiceOption;
// import com.redabysslucia.dragonrise_reforge.network.ModNetwork;
// import com.redabysslucia.dragonrise_reforge.network.QuickVoiceAttackPacket;
// import com.redabysslucia.dragonrise_reforge.network.QuickVoiceRequestPacket;

import java.util.List;

/**
 * 快捷口令的客户端状态机（纯数据 + 逻辑，不碰任何 UI/输入设备）。
 *
 * <p>和红锤原版的区别：原来它是一块 {@link net.minecraft.client.gui.screens.Screen}，
 * 打开时原版会<b>释放鼠标</b>、停掉视角控制；现在改成 HUD 叠层（{@link QuickVoiceOverlay}），
 * 状态只存在这里，选择<b>只接受数字键</b>，鼠标完全不被接管，转视角不受影响。</p>
 *
 * <ul>
 *   <li><b>根级</b>：1 索敌 / 2 攻击；</li>
 *   <li><b>索敌</b>：一按就发（当场量方位角 + 准星距离），发完关菜单；</li>
 *   <li><b>攻击</b>：三级 —— 弹种 → 目标 → 命中/未命中，每选完一级往服务端报一次。</li>
 * </ul>
 *
 * <p>层级状态放在静态字段里是安全的：整条链路只在客户端主线程（tick / 渲染 / 输入事件）里跑。</p>
 */
public final class QuickVoiceMenu {

    /** 菜单当前停在哪一级 */
    public enum Step {
        /** 根级：索敌 / 攻击 */
        ROOT,
        /** 攻击 · 第一级：弹种 */
        AMMO,
        /** 攻击 · 第二级：目标 */
        TARGET,
        /** 攻击 · 第三级：命中 / 未命中 */
        RESULT
    }

    /** 当前分组；null = 菜单关着 */
    private static QuickVoiceGroup group;
    /** 当前层级 */
    private static Step step = Step.ROOT;
    /** 攻击流程里已选的弹种 */
    private static AttackAmmo ammo;
    /** 攻击流程里已选的目标 */
    private static AttackTarget target;

    private QuickVoiceMenu() {
    }

    // ------------------------------------------------------------------ 开关与层级

    /**
     * 打开某一组。
     *
     * @param opened 分组
     */
    public static void open(QuickVoiceGroup opened) {
        group = opened;
        step = Step.ROOT;
        ammo = null;
        target = null;
    }

    /**
     * 关掉菜单。
     */
    public static void close() {
        group = null;
        step = Step.ROOT;
        ammo = null;
        target = null;
    }

    /**
     * 菜单现在开着吗。
     *
     * @return 开着则 true
     */
    public static boolean isOpen() {
        return group != null;
    }

    /**
     * 当前分组。
     *
     * @return 分组；关着时为 null
     */
    public static QuickVoiceGroup group() {
        return group;
    }

    /**
     * 当前层级。
     *
     * @return 层级
     */
    public static Step step() {
        return step;
    }

    /**
     * 当前这一级要显示/可选的条目。
     *
     * @return 条目列表；空组返回空列表
     */
    public static List<? extends QuickVoiceChoice> choices() {
        if (group == null) {
            return List.of();
        }
        return switch (step) {
            case ROOT -> group.options();
            case AMMO -> List.of(AttackAmmo.values());
            case TARGET -> List.of(AttackTarget.values());
            case RESULT -> List.of(AttackResult.values());
        };
    }

    // ------------------------------------------------------------------ 输入（只来自键盘）

    /**
     * 退回上一级（根级再退就关菜单）。
     */
    public static void back() {
        switch (step) {
            case RESULT -> step = Step.TARGET;
            case TARGET -> step = Step.AMMO;
            case AMMO -> step = Step.ROOT;
            default -> close();
        }
    }

    /**
     * 选中第 index 项（菜单上显示的序号是 index + 1）。
     *
     * @param index 从 0 开始
     */
    public static void select(int index) {
        /* 旧版快捷语音选项和发包逻辑，保留供迁移。
        List<? extends QuickVoiceChoice> choices = choices();
        if (index < 0 || index >= choices.size()) {
            return;
        }
        switch (step) {
            case ROOT -> {
                if (choices.get(index) == QuickVoiceOption.CONTACT) {
                    // 报数就在这一下量：方位角取相机偏航，距离取准星射线落点
                    net.minecraft.client.Minecraft minecraft =
                            net.minecraft.client.Minecraft.getInstance();
                    ModNetwork.PACKET_HANDLER.sendToServer(new QuickVoiceRequestPacket(
                            group.id(), QuickVoiceOption.CONTACT.id(),
                            QuickVoiceAim.bearing(minecraft), QuickVoiceAim.distance(minecraft)));
                    close();
                } else if (choices.get(index) == QuickVoiceOption.ATTACK) {
                    // 先叫炮手（Gunner.），同时进弹种子菜单
                    ModNetwork.PACKET_HANDLER.sendToServer(new QuickVoiceAttackPacket(
                            QuickVoiceAttackPacket.STAGE_START, 0, 0, 0));
                    step = Step.AMMO;
                }
            }
            case AMMO -> {
                ammo = (AttackAmmo) choices.get(index);
                // 弹种选完不出声：要跟目标一起念，见下一步
                step = Step.TARGET;
            }
            case TARGET -> {
                target = (AttackTarget) choices.get(index);
                ModNetwork.PACKET_HANDLER.sendToServer(new QuickVoiceAttackPacket(
                        QuickVoiceAttackPacket.STAGE_COMBO, ammo.id(), target.id(), 0));
                step = Step.RESULT;
            }
            case RESULT -> {
                AttackResult result = (AttackResult) choices.get(index);
                ModNetwork.PACKET_HANDLER.sendToServer(new QuickVoiceAttackPacket(
                        QuickVoiceAttackPacket.STAGE_RESULT, ammo.id(), target.id(), result.id()));
                close();
            }
        }
        */
    }
}
