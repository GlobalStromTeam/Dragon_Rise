package com.redabysslucia.dragonrise_reforge.commander;

/**
 * 快捷口令菜单顶层的"可发送条目"。
 *
 * <p>按 Z 打开的菜单里现在有两项：{@code 1. 索敌}、{@code 2. 攻击}。
 * 以后要加"需要支援""全体下车"之类，往这里加常量、再到 {@link QuickVoiceGroup} 里挂上即可。</p>
 */
public enum QuickVoiceOption implements QuickVoiceChoice {

    /** 索敌：接敌语音 + 方位角（三位数字）+ 距离（非常近 / 报距）。一按就发。 */
    CONTACT(0, "voice.dragonrise_reforge.option.contact"),

    /** 攻击：先叫炮手，再走"弹种 → 目标 → 命中/未命中"三级子菜单。 */
    ATTACK(1, "voice.dragonrise_reforge.option.attack");

    /** 网络 id（跨端用，别随便改） */
    private final int id;
    /** 菜单里的显示名语言键 */
    private final String nameKey;

    QuickVoiceOption(int id, String nameKey) {
        this.id = id;
        this.nameKey = nameKey;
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
     * 按 id 找条目。
     *
     * @param id 网络 id
     * @return 条目；非法 id 返回 null
     */
    public static QuickVoiceOption byId(int id) {
        for (QuickVoiceOption option : values()) {
            if (option.id == id) {
                return option;
            }
        }
        return null;
    }
}
