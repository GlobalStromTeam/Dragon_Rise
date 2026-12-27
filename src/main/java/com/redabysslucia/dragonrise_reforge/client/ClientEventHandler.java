package com.redabysslucia.dragonrise_reforge.client;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.compat.DynamicLightsCompat;
import com.redabysslucia.dragonrise_reforge.client.overlay.M270BallisticOverlay;
import com.redabysslucia.dragonrise_reforge.client.overlay.SupplyProgressOverlay;
import com.redabysslucia.dragonrise_reforge.client.overlay.VehicleBackgroundOverlay;
import com.redabysslucia.dragonrise_reforge.client.particle.SignalSmokeParticle;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import com.redabysslucia.dragonrise_reforge.init.ModParticleTypes;
import com.redabysslucia.dragonrise_reforge.resource.model.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientEventHandler {

    @SubscribeEvent
    public static void registerParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticleTypes.SIGNAL_SMOKE.get(), SignalSmokeParticle.Provider::new);
    }

    /**
     * 把照明弹实体注册为 Dynamic Lights 动态光源（亮度 15）。
     * 框架的实体光源集合按 DynamicLightHandlers 注册表填充（canLightUp/getLuminance），
     * 只靠 mixin 拦截帮助方法不够 —— 注册表里有条目才会把实体纳入光源集合。
     * （机制同 HandheldMoon 盈月的 Setup。）
     * <p>
     * 动态光影是<b>软依赖</b>（纯客户端可选 mod）：未安装时跳过注册，游戏照常运行，
     * 只是照明弹没有大范围补光效果。所有类引用都经 DynamicLightsCompat 隔离。
     */
    @SubscribeEvent
    public static void registerStarShellDynamicLight(FMLClientSetupEvent event) {
        if (!DynamicLightsCompat.isLoaded()) {
            Dragonrise_reforge.LOGGER.info(
                    "Dragonrise: dynamic lights ({}) not installed — star shell lighting disabled (soft dependency)",
                    DynamicLightsCompat.MOD_ID);
            return;
        }
        event.enqueueWork(DynamicLightsCompat::registerStarShellHandler);
        Dragonrise_reforge.LOGGER.info("Dragonrise: star shell registered as dynamic light source");
    }

    @SubscribeEvent
    public static void registerGuiOverlays(RegisterGuiOverlaysEvent event) {
        event.registerBelowAll(
            Dragonrise_reforge.MODID + "_vehicle_background",
            new VehicleBackgroundOverlay()
        );
        event.registerBelowAll(
            Dragonrise_reforge.MODID + "_supply_progress",
            new SupplyProgressOverlay()
        );
        event.registerBelowAll(
            Dragonrise_reforge.MODID + "_m270_ballistic",
            new M270BallisticOverlay()
        );
        /* 快捷口令菜单随便携电台停用，保留供迁移。
        event.registerAboveAll(
            Dragonrise_reforge.MODID + "_quick_voice",
            new com.redabysslucia.dragonrise_reforge.client.commander.QuickVoiceOverlay()
        );
        */
        Dragonrise_reforge.LOGGER.info("Dragonrise overlays registered");
    }

    @SubscribeEvent
    public static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener)
                com.redabysslucia.dragonrise_reforge.client.animation.VehicleTrackAnimation::reload);
        event.registerReloadListener(com.redabysslucia.dragonrise_reforge.client.secondarymotion.VehicleSecondaryMotionLoader.INSTANCE);
        event.registerReloadListener(VehicleModelReloadListener.INSTANCE);
        event.registerReloadListener(VehicleLODModelReloadListener.INSTANCE);
        event.registerReloadListener(ArmorModelReloadListener.INSTANCE);
        event.registerReloadListener(EntityModelReloadListener.INSTANCE);
        event.registerReloadListener(ItemModelReloadListener.INSTANCE);
        event.registerReloadListener(ProjectileModelReloadListener.INSTANCE);
        event.registerReloadListener(BlockModelReloadListener.INSTANCE);
        // EngineAudio 与挡位表由服务端数据包统一加载并同步，避免 assets 覆盖物理参数。
        // 座位 HUD 覆盖贴图（Seats[i].OverlayTexture）走服务端 data/ 资源 +
        // SeatOverlaySyncMessage 同步，不在客户端资源包注册（客户端只看得到 assets/）
        Dragonrise_reforge.LOGGER.info("Dragonrise SBM model reload listeners registered");
    }
}
