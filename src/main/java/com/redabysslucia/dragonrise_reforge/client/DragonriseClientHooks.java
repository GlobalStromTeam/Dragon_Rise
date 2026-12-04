package com.redabysslucia.dragonrise_reforge.client;

import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;

/**
 * 纯客户端钩子：所有会触及 {@code net.minecraft.client.*} / {@code net.minecraftforge.client.*}
 * 的注册都集中在这里，由 {@code Dragonrise_reforge} 构造器通过
 * {@code DistExecutor.unsafeRunWhenOn(Dist.CLIENT, ...)} 惰性调用。
 *
 * <p>这样专用服务端加载主类时不会解析 {@code ConfigScreenHandler}（它签名里带
 * {@code Screen}），也就不会触发 RuntimeDistCleaner 的
 * "Attempted to load class net/minecraft/client/gui/screens/Screen for invalid dist DEDICATED_SERVER"。
 */
public final class DragonriseClientHooks {

    private DragonriseClientHooks() {
    }

    /** Mod 列表里那个"配置"按钮的界面工厂。 */
    public static void registerConfigScreen() {
        ModLoadingContext.get().registerExtensionPoint(
                ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory(
                        (mc, parent) -> new DragonriseConfigScreen(parent)));
    }
}
