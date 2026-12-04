package com.redabysslucia.dragonrise_reforge.util;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

/**
 * 双端安全的中转站：给 mixin / 通用代码提供调用客户端逻辑的入口，而**不在自己的常量池里
 * 直接引用客户端类**。
 *
 * <p>为什么必须中转：{@code VehicleMovementMessageAdvancedMixin} 把这段逻辑注入了 SBW 的
 * {@code VehicleMovementMessage}（一个双端都要加载的网络类）。注入后的字节码里若直接
 * {@code invokestatic AdvancedDrivingClient.filterKeys}，专用服务端加载该类时验证器会去解析
 * 目标类 → 加载带 {@code @OnlyIn(Dist.CLIENT)} 的 {@code AdvancedDrivingClient} →
 * RuntimeDistCleaner 抛 "Attempted to load class ... for invalid dist DEDICATED_SERVER"，
 * 整个 SBW 网络注册连带失败。
 *
 * <p>这里的 lambda 是 {@code invokedynamic}，只在真正执行（客户端侧）时才 bootstrap 并解析
 * 客户端类；服务端分支直接返回 null，永远不碰客户端类。
 */
public final class AdvancedDrivingHooks {

    private AdvancedDrivingHooks() {
    }

    /** 客户端按「载具操作高级模式」改写输入位；服务端原样返回。 */
    public static short filterKeys(short keys) {
        Short filtered = DistExecutor.unsafeCallWhenOn(Dist.CLIENT,
                () -> () -> com.redabysslucia.dragonrise_reforge.client.AdvancedDrivingClient.filterKeys(keys));
        return filtered == null ? keys : filtered;
    }
}
