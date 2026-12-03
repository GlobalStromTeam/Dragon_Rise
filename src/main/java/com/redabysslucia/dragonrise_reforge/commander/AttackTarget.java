package com.redabysslucia.dragonrise_reforge.commander;

import com.redabysslucia.dragonrise_reforge.sound.VoiceClip;

/**
 * 攻击口令 · 第三级：打什么目标。
 *
 * <p>目标选完的那一刻，才把"弹种 + 目标"连起来念（例如 Sabot. → Truck.），
 * 这也就是设计里说的"组合播放"。</p>
 */
public enum AttackTarget implements QuickVoiceChoice {

    /** 坦克（Tank!） */
    TANK(0, "voice.dragonrise_reforge.attack.target.tank", VoiceClip.TANK),
    /** 装甲车（PC.） */
    PC(1, "voice.dragonrise_reforge.attack.target.pc", VoiceClip.PC),
    /** 卡车（Truck.） */
    TRUCK(2, "voice.dragonrise_reforge.attack.target.truck", VoiceClip.TRUCK);

    /** 网络 id */
    private final int id;
    /** 显示名语言键 */
    private final String nameKey;
    /** 对应的语音片 */
    private final VoiceClip clip;

    AttackTarget(int id, String nameKey, VoiceClip clip) {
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
     * @return 目标类型；非法 id 返回 null
     */
    public static AttackTarget byId(int id) {
        for (AttackTarget target : values()) {
            if (target.id == id) {
                return target;
            }
        }
        return null;
    }
}
