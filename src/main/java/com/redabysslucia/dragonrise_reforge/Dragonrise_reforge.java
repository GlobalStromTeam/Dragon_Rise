package com.redabysslucia.dragonrise_reforge;

import com.mojang.logging.LogUtils;
import com.redabysslucia.dragonrise_reforge.client.outline.render.OutlineRenderer;
import com.redabysslucia.dragonrise_reforge.init.ModBlocks;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import com.redabysslucia.dragonrise_reforge.raid.VillageRaids;
import com.redabysslucia.dragonrise_reforge.init.ModItems;
import com.redabysslucia.dragonrise_reforge.init.ModParticleTypes;
import com.redabysslucia.dragonrise_reforge.init.ModRecipeSerializers;
import com.redabysslucia.dragonrise_reforge.init.ModSounds;
import com.redabysslucia.dragonrise_reforge.init.ModTabs;
import com.redabysslucia.dragonrise_reforge.network.ModNetwork;
import com.redabysslucia.dragonrise_reforge.worldgen.city.CityModule;
import com.rhythm.dragon_vehicle_deployer.DragonVehicleDeployer;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.MissingMappingsEvent;
import org.slf4j.Logger;

@SuppressWarnings("removal")

@Mod(Dragonrise_reforge.MODID)
public class Dragonrise_reforge {

        public static final String MODID = "dragonrise_reforge";

        public static final Logger LOGGER = LogUtils.getLogger();

        public Dragonrise_reforge() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();

        ModBlocks.REGISTRY.register(bus);
        ModBlocks.BLOCK_ENTITIES.register(bus);
        VillageRaids.EFFECTS.register(bus);
        // Keep the original structure IDs and commands for existing city worlds.
        if (!ModList.get().isLoaded("drcity")) {
            CityModule.register(bus);
        }
        ModItems.register(bus);
        ModEntities.REGISTRY.register(bus);
        ModTabs.TABS.register(bus);
        ModSounds.REGISTRY.register(bus);
        // 快捷口令语音片（从 ywzj_redhammer 搬来）
        com.redabysslucia.dragonrise_reforge.sound.ModVoiceSounds.register(bus);
        ModRecipeSerializers.REGISTRY.register(bus);
        ModParticleTypes.REGISTRY.register(bus);
        DragonVehicleDeployer.register(bus);

        // 配置：客户端（驾驶偏好、夜视颜色）+ 服务端（管理员强制策略）
        net.minecraftforge.fml.ModLoadingContext.get().registerConfig(
                net.minecraftforge.fml.config.ModConfig.Type.CLIENT,
                com.redabysslucia.dragonrise_reforge.config.DragonriseConfig.CLIENT_SPEC);
        net.minecraftforge.fml.ModLoadingContext.get().registerConfig(
                net.minecraftforge.fml.config.ModConfig.Type.SERVER,
                com.redabysslucia.dragonrise_reforge.config.DragonriseConfig.SERVER_SPEC);

        // 配置界面：Forge 不会自动生成，必须自己注册工厂，否则 Mod 列表里的"配置"按钮是灰的。
        // 这一段搬进 client.DragonriseClientHooks 并用 DistExecutor 惰性调用：
        // 服务端加载主类时不再解析 ConfigScreenHandler（其签名带 client-only 的 Screen）。
        net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> com.redabysslucia.dragonrise_reforge.client.DragonriseClientHooks::registerConfigScreen);

        bus.addListener(this::commonSetup);
        bus.addListener(this::setupClient);

        MinecraftForge.EVENT_BUS.register(this);
    }

        @SubscribeEvent
        public void remapLegacyVehicles(MissingMappingsEvent event) {
                for (var mapping : event.getMappings(ForgeRegistries.Keys.ENTITY_TYPES, MODID)) {
                        switch (mapping.getKey().getPath()) {
                                case "ac130" -> mapping.remap(com.atsuishio.superbwarfare.init.ModEntities.AC_130H.get());
                                case "ac130_missile" -> mapping.remap(com.atsuishio.superbwarfare.init.ModEntities.AGM_65.get());
                                case "t80b" -> mapping.remap(ModEntities.T80U.get());
                                case "sbc" -> mapping.remap(ModEntities.KARAK_640.get());
                                case "kraka_commander" -> mapping.remap(ModEntities.KARAK_640_COMMANDER.get());
                                case "kraka_milan_f1" -> mapping.remap(ModEntities.KARAK_640_MILAN_F1.get());
                        }
                }
        }

        private void commonSetup(final FMLCommonSetupEvent event) {
                // Some common setup code
                LOGGER.info("HELLO FROM COMMON SETUP");
                LOGGER.info("DIRT BLOCK >> {}", ForgeRegistries.BLOCKS.getKey(Blocks.DIRT));
                ModNetwork.register();
        }

        public void dragonrise_reforge() {
                MinecraftForge.EVENT_BUS.register(this);
                FMLJavaModLoadingContext.get().getModEventBus().addListener(this::setupClient);
        }

        private void setupClient(final FMLClientSetupEvent event) {
                event.enqueueWork(() -> {
                        // Initialize outline rendering system
                        try {
                            OutlineRenderer.init();
                            OutlineRenderer.register(); // 注册到事件总线
                            LOGGER.info("Outline rendering system initialized");
                        } catch (Exception e) {
                            LOGGER.error("Failed to initialize outline rendering system", e);
                        }
                });
        }
}
