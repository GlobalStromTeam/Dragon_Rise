package com.redabysslucia.dragonrise_reforge.commander;

/**
 * 快捷口令菜单里可以选的一项（顶层条目和二级条目都用它）。
 *
 * <p>菜单本身只认这两个方法：显示名 + 网络 id。至于是"立刻发一句"还是"进入下一级"，
 * 由 {@link com.redabysslucia.dragonrise_reforge.client.commander.QuickVoiceScreen} 按当前处于哪一级决定。</p>
 */
public interface QuickVoiceChoice {

    /**
     * 网络 id（跨端用，别随便改）。
     *
     * @return id
     */
    int id();

    /**
     * 显示名的语言键。
     *
     * @return 语言键
     */
    String nameKey();
}
