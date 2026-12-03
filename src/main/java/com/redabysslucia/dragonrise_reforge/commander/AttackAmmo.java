package com.redabysslucia.dragonrise_reforge.commander;

import com.redabysslucia.dragonrise_reforge.sound.VoiceClip;

/**
 * 攻击口令 · 第二级：打什么弹。
 *
 * <p>选中它<b>不立刻出声</b>——按设计，"弹种 + 目标"是等目标也选完以后一起念的
 * （{@code 穿甲弹 → 卡车}），见 {@link AttackTarget}。</p>
 */
public enum AttackAmmo implements QuickVoiceChoice {

    /** 穿甲弹（Sabot.） */
    SABOT(0, "voice.dragonrise_reforge.attack.ammo.sabot", VoiceClip.SABOT),
    /** 导弹（Missile.） */
    MISSILE(1, "voice.dragonrise_reforge.attack.ammo.missile", VoiceClip.MISSILE),
    /** 烟雾弹（Smoke.） */
    SMOKE(2, "voice.dragonrise_reforge.attack.ammo.smoke", VoiceClip.SMOKE);

    /** 网络 id */
    private final int id;
    /** 显示名语言键 */
    private final String nameKey;
    /** 对应的语音片 */
    private final VoiceClip clip;

    AttackAmmo(int id, String nameKey, VoiceClip clip) {
        this.id = id;
        this.nameKey = nameKey;
        this.clip = clip;
    }

    @Override
    public int id() {
        return id;
    }

    @Override
    public String nameKey() {
        return nameKey;
    }

    /**
     * 这一项对应的语音片。
     *
     * @return 语音片
     */
    public VoiceClip clip() {
        return clip;
    }

    /**
     * 按 id 找。
     *
     * @param id 网络 id
     * @return 弹种；非法 id 返回 null
     */
    public static AttackAmmo byId(int id) {
        for (AttackAmmo ammo : values()) {
            if (ammo.id == id) {
                return ammo;
            }
        }
        return null;
    }
}
