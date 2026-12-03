package com.redabysslucia.dragonrise_reforge.commander;

import java.util.List;

/**
 * 快捷口令的三个分组，一一对应 Z / X / C 三个键位。
 *
 * <p>键位含义由用户定：<b>Z = 索敌 + 攻击</b>，X / C 先<b>预留</b>（按键能开菜单，但里面是空的），
 * 以后要加第二、第三组口令时，只要往对应的 {@code options} 里塞 {@link QuickVoiceOption} 就行，
 * UI 和网络协议都不用动。</p>
 */
public enum QuickVoiceGroup {

    /** Z 键：索敌 / 攻击（目前唯一有内容的一组） */
    Z(0, "hud.dragonrise_reforge.voice.group.z", List.of(QuickVoiceOption.CONTACT, QuickVoiceOption.ATTACK)),
    /** X 键：预留 */
    X(1, "hud.dragonrise_reforge.voice.group.x", List.of()),
    /** C 键：预留 */
    C(2, "hud.dragonrise_reforge.voice.group.c", List.of());

    /** 网络 id */
    private final int id;
    /** 分组标题语言键 */
    private final String titleKey;
    /** 该组包含的条目（顺序即菜单里 1、2、3… 的顺序） */
    private final List<QuickVoiceOption> options;

    QuickVoiceGroup(int id, String titleKey, List<QuickVoiceOption> options) {
        this.id = id;
        this.titleKey = titleKey;
        this.options = options;
    }

    /**
     * 网络 id。
     *
     * @return id
     */
    public int id() {
        return id;
    }

    /**
     * 分组标题的语言键。
     *
     * @return 语言键
     */
    public String titleKey() {
        return titleKey;
    }

    /**
     * 该组的条目（只读）。
     *
     * @return 条目列表
     */
    public List<QuickVoiceOption> options() {
        return options;
    }

    /**
     * 该组第 index 个条目（菜单里的 "1" 对应 index 0）。
     *
     * @param index 从 0 开始
     * @return 条目；越界返回 null
     */
    public QuickVoiceOption optionAt(int index) {
        return index < 0 || index >= options.size() ? null : options.get(index);
    }

    /**
     * 按 id 找分组。
     *
     * @param id 网络 id
     * @return 分组；非法 id 返回 null
     */
    public static QuickVoiceGroup byId(int id) {
        for (QuickVoiceGroup group : values()) {
            if (group.id == id) {
                return group;
            }
        }
        return null;
    }
}
