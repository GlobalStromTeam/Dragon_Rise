package com.redabysslucia.dragonrise_reforge.commander;

import com.redabysslucia.dragonrise_reforge.sound.VoiceClip;

/**
 * 攻击口令 · 收尾：打中没打中。
 *
 * <p>两类各有两个录音，随机挑一句（命中：Impact. On target. / Nice shot.；
 * 未命中：Miss. / On target. No kill.）。选中这一项就念，念完口令结束。</p>
 */
public enum AttackResult implements QuickVoiceChoice {

    /** 命中 */
    HIT(0, "voice.dragonrise_reforge.attack.result.hit", true),
    /** 未命中 */
    MISS(1, "voice.dragonrise_reforge.attack.result.miss", false);

    /** 网络 id */
    private final int id;
    /** 显示名语言键 */
    private final String nameKey;
    /** 是不是"命中" */
    private final boolean hit;

    AttackResult(int id, String nameKey, boolean hit) {
        this.id = id;
        this.nameKey = nameKey;
        this.hit = hit;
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
     * 这一项的语音片（两种录音里挑一个）。
     *
     * @param variant 变体下标（会被收敛到 0-1）
     * @return 语音片
     */
    public VoiceClip clip(int variant) {
        return hit ? VoiceClip.hit(variant) : VoiceClip.miss(variant);
    }

    /**
     * 这一类有几个录音。
     *
     * @return 数量
     */
    public int variantCount() {
        return hit ? VoiceClip.hitCount() : VoiceClip.missCount();
    }

    /**
     * 按 id 找。
     *
     * @param id 网络 id
     * @return 结果；非法 id 返回 null
     */
    public static AttackResult byId(int id) {
        for (AttackResult result : values()) {
            if (result.id == id) {
                return result;
            }
        }
        return null;
    }
}
