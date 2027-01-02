package com.redabysslucia.dragonrise_reforge.init;

import com.redabysslucia.dragonrise_reforge.item.*;
import com.redabysslucia.dragonrise_reforge.item.armor.*;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.GameMasterBlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import com.redabysslucia.dragonrise_reforge.entities.PeacekeeperEntity;
import java.util.EnumMap;
import java.util.Map;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import com.redabysslucia.dragonrise_reforge.items.IedItem;
import com.redabysslucia.dragonrise_reforge.items.PhoneItem;

public class ModItems {

    public static final DeferredRegister<Item> REGISTRY = DeferredRegister.create(ForgeRegistries.ITEMS, Dragonrise_reforge.MODID);

    public static void register(IEventBus eventBus) {
        REGISTRY.register(eventBus);
    }

    public static final RegistryObject<Item> TAB_ICON = REGISTRY.register("tab_icon", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> PTSD_ICON = REGISTRY.register("ptsd_icon", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> SF_TAB_ICON = REGISTRY.register("sf_tab_icon", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> SOC_TAB_ICON = REGISTRY.register("soc_tab_icon", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> WW2_TAB_ICON = REGISTRY.register("ww2_tab_icon", () -> new Item(new Item.Properties()));

    public static final RegistryObject<Item> MISC_ICON = REGISTRY.register("misc_icon", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> ENTITY_SENSOR = REGISTRY.register("entity_sensor",
            () -> new GameMasterBlockItem(ModBlocks.ENTITY_SENSOR.get(), new Item.Properties()));
    public static final RegistryObject<Item> SCRIPT_ENTITY_SPAWNER = REGISTRY.register("script_entity_spawner",
            () -> new GameMasterBlockItem(ModBlocks.SCRIPT_ENTITY_SPAWNER.get(), new Item.Properties()));
    public static final RegistryObject<Item> SCRIPT_VEHICLE_SPAWNER = REGISTRY.register("script_vehicle_spawner",
            () -> new GameMasterBlockItem(ModBlocks.SCRIPT_VEHICLE_SPAWNER.get(), new Item.Properties()));
    public static final RegistryObject<Item> ACE_DRIVER_TROPHY = REGISTRY.register("ace_driver_trophy",
            () -> new BlockItem(ModBlocks.ACE_DRIVER_TROPHY.get(), new Item.Properties()));
    public static final RegistryObject<Item> DEFENDER_TROPHY = REGISTRY.register("defender_trophy",
            () -> new BlockItem(ModBlocks.DEFENDER_TROPHY.get(), new Item.Properties()));
    public static final RegistryObject<Item> UN_HELMET_WREATH = REGISTRY.register("un_helmet_wreath",
            () -> new BlockItem(ModBlocks.UN_HELMET_WREATH.get(), new Item.Properties()));

    public static final RegistryObject<Item> MK19_DEPLOYER = REGISTRY.register("mk19", MK19Deployer::new);
    public static final RegistryObject<Item> HJ8_DEPLOYER = REGISTRY.register("hj8", HJ8Deployer::new);
    public static final RegistryObject<Item> R9M133_DEPLOYER = REGISTRY.register("9m133", R9M133Deployer::new);
    public static final RegistryObject<Item> MILAN_F1_DEPLOYER = REGISTRY.register("milan_f1", MilanF1Deployer::new);
    public static final RegistryObject<Item> IED = REGISTRY.register("ied", IedItem::new);
    public static final RegistryObject<Item> PHONE = REGISTRY.register("phone", PhoneItem::new);
    public static final RegistryObject<Item> ZU23_DEPLOYER = REGISTRY.register("zu23", ZU23Deployer::new);
    public static final RegistryObject<Item> FH70_155MM_DEPLOYER = REGISTRY.register("fh70_155mm",
            () -> new FixedGunDeployer(ModEntities.FH70_155MM));
    public static final RegistryObject<Item> HOWZ_MOD56_105MM_DEPLOYER = REGISTRY.register("howz_mod56_105mm",
            () -> new FixedGunDeployer(ModEntities.HOWZ_MOD56_105MM));
    public static final RegistryObject<Item> HOWZ_M101_105MM_L27_DEPLOYER = REGISTRY.register("howz_m101_105mm_l27",
            () -> new FixedGunDeployer(ModEntities.HOWZ_M101_105MM_L27));
    public static final RegistryObject<Item> TAMPELLA_120MM_DEPLOYER = REGISTRY.register("tampella_120mm",
            () -> new FixedGunDeployer(ModEntities.TAMPELLA_120MM));
    public static final RegistryObject<Item> DCA_BOFORS_UPGRADE_DEPLOYER = REGISTRY.register("dca_bofors_upgrade",
            () -> new FixedGunDeployer(ModEntities.DCA_BOFORS_UPGRADE));
    public static final RegistryObject<Item> BOFORS_40MM_L70_DEPLOYER = REGISTRY.register("bofors_40mm_l70",
            () -> new FixedGunDeployer(ModEntities.BOFORS_40MM_L70));
    public static final RegistryObject<Item> FAGOT_DEPLOYER = REGISTRY.register("fagot",
            () -> new FixedGunDeployer(ModEntities.FAGOT));
    public static final RegistryObject<Item> DCA_FK20_2_20MM_DEPLOYER = REGISTRY.register("dca_fk20_2_20mm",
            () -> new FixedGunDeployer(ModEntities.DCA_FK20_2_20MM));
    public static final RegistryObject<Item> qjz89_DEPLOYER = REGISTRY.register("qjz89", qjz89Deployer::new);
    public static final RegistryObject<Item> DSHK_DEPLOYER = REGISTRY.register("dshk", DSHKDeployer::new);
    public static final RegistryObject<Item> SPG9_DEPLOYER = REGISTRY.register("spg9", SPG9Deployer::new);
    public static final RegistryObject<Item> M2_DEPLOYER = REGISTRY.register("m2", M2Deployer::new);
    public static final RegistryObject<Item> SHIELD_DEPLOYER = REGISTRY.register("shield", SHIELDDeployer::new);
    public static final RegistryObject<Item> AMMO_SUPPLY_STATION_DEPLOYER = REGISTRY.register("ammo_supply_station", AmmoSupplyStationDeployer::new);
    public static final RegistryObject<Item> GENERATOR_DEPLOYER = REGISTRY.register("generator_deployer", GeneratorDeployer::new);
    public static final RegistryObject<Item> CN21 = REGISTRY.register("cn21", CN21::new);
    public static final RegistryObject<Item> CNCHEST = REGISTRY.register("cnchest", CNchest::new);
    public static final RegistryObject<Item> CNFAST = REGISTRY.register("cnfast", CNfast::new);
    public static final RegistryObject<Item> MSV_CHEST = REGISTRY.register("msv_chest", MSVChest::new);
    public static final RegistryObject<Item> USMC_2001_HELMET = REGISTRY.register("usmc_2001_helmet",
            () -> new Usmc2001Armor(net.minecraft.world.item.ArmorItem.Type.HELMET));
    public static final RegistryObject<Item> USMC_2001_CHEST = REGISTRY.register("usmc_2001_chest",
            () -> new Usmc2001Armor(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<Item> USMC_2001_PANTS = REGISTRY.register("usmc_2001_pants",
            () -> new Usmc2001Armor(net.minecraft.world.item.ArmorItem.Type.LEGGINGS));
    public static final RegistryObject<Item> SOVIET_1988_HELMET = REGISTRY.register("soviet_1988_helmet",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.HELMET, "soviet_1988"));
    public static final RegistryObject<Item> SOVIET_1988_CHEST = REGISTRY.register("soviet_1988_chest",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, "soviet_1988"));
    public static final RegistryObject<Item> SOVIET_1988_PANTS = REGISTRY.register("soviet_1988_pants",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, "soviet_1988"));
    public static final RegistryObject<Item> VDV_BEREZKA_HELMET = REGISTRY.register("vdv_berezka_helmet",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.HELMET, "vdv_berezka"));
    public static final RegistryObject<Item> VDV_BEREZKA_CHEST = REGISTRY.register("vdv_berezka_chest",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, "vdv_berezka"));
    public static final RegistryObject<Item> VDV_BEREZKA_PANTS = REGISTRY.register("vdv_berezka_pants",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, "vdv_berezka"));
    public static final RegistryObject<Item> RUSSIAN_1995_HELMET = REGISTRY.register("russian_1995_helmet",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.HELMET, "russian_1995"));
    public static final RegistryObject<Item> RUSSIAN_1995_CHEST = REGISTRY.register("russian_1995_chest",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, "russian_1995"));
    public static final RegistryObject<Item> RUSSIAN_1995_PANTS = REGISTRY.register("russian_1995_pants",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, "russian_1995"));
    public static final RegistryObject<Item> BRITISH_1991_HELMET = REGISTRY.register("british_1991_helmet",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.HELMET, "british_1991"));
    public static final RegistryObject<Item> BRITISH_1991_CHEST = REGISTRY.register("british_1991_chest",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, "british_1991"));
    public static final RegistryObject<Item> BRITISH_1991_PANTS = REGISTRY.register("british_1991_pants",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, "british_1991"));
    public static final RegistryObject<Item> GERMAN_FLECKTARN_HELMET = REGISTRY.register("german_flecktarn_helmet",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.HELMET, "german_flecktarn"));
    public static final RegistryObject<Item> GERMAN_FLECKTARN_BOONIE = REGISTRY.register("german_flecktarn_boonie",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.HELMET, "german_flecktarn_boonie"));
    public static final RegistryObject<Item> GERMAN_FLECKTARN_CHEST = REGISTRY.register("german_flecktarn_chest",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, "german_flecktarn"));
    public static final RegistryObject<Item> GERMAN_FLECKTARN_PANTS = REGISTRY.register("german_flecktarn_pants",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, "german_flecktarn"));
    public static final RegistryObject<Item> OMON_HELMET = REGISTRY.register("omon_helmet",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.HELMET, "omon"));
    public static final RegistryObject<Item> OMON_CHEST = REGISTRY.register("omon_chest",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, "omon"));
    public static final RegistryObject<Item> OMON_PANTS = REGISTRY.register("omon_pants",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, "omon"));
    public static final RegistryObject<Item> SAS_HELMET = REGISTRY.register("sas_helmet",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.HELMET, "sas"));
    public static final RegistryObject<Item> SAS_CHEST = REGISTRY.register("sas_chest",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, "sas"));
    public static final RegistryObject<Item> SAS_PANTS = REGISTRY.register("sas_pants",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, "sas"));
    public static final RegistryObject<Item> FSB_HELMET = REGISTRY.register("fsb_helmet",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.HELMET, "fsb"));
    public static final RegistryObject<Item> FSB_CHEST = REGISTRY.register("fsb_chest",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, "fsb"));
    public static final RegistryObject<Item> FSB_PANTS = REGISTRY.register("fsb_pants",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, "fsb"));
    public static final RegistryObject<Item> DELTA_1993_HELMET = REGISTRY.register("delta_1993_helmet",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.HELMET, "delta_1993"));
    public static final RegistryObject<Item> DELTA_1993_CHEST = REGISTRY.register("delta_1993_chest",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, "delta_1993"));
    public static final RegistryObject<Item> DELTA_1993_PANTS = REGISTRY.register("delta_1993_pants",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, "delta_1993"));
    public static final RegistryObject<Item> RU_FROGMAN_HELMET = REGISTRY.register("ru_frogman_helmet",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.HELMET, "ru_frogman"));
    public static final RegistryObject<Item> RU_FROGMAN_CHEST = REGISTRY.register("ru_frogman_chest",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, "ru_frogman"));
    public static final RegistryObject<Item> RU_FROGMAN_PANTS = REGISTRY.register("ru_frogman_pants",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, "ru_frogman"));
    public static final java.util.List<RegistryObject<Item>> COLD_WAR_UNIFORMS = ColdWarUniforms.register(REGISTRY);
    public static final RegistryObject<Item> SU_ALPHA_FOREST_HELMET = REGISTRY.register("su_alpha_forest_helmet",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.HELMET, "su_alpha_forest"));
    public static final RegistryObject<Item> SU_ALPHA_SLATE_HELMET = REGISTRY.register("su_alpha_slate_helmet",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.HELMET, "su_alpha_slate"));
    public static final RegistryObject<Item> SU_ALPHA_SAND_HELMET = REGISTRY.register("su_alpha_sand_helmet",
            () -> new FieldUniformArmor(net.minecraft.world.item.ArmorItem.Type.HELMET, "su_alpha_sand"));
    public static final RegistryObject<Item> GORKA3 = REGISTRY.register("gorka3", Gorka3::new);
    public static final RegistryObject<Item> ALJIN_HELMET = REGISTRY.register("aljin_helmet", AljinHelmet::new);
    public static final RegistryObject<Item> ALJIN_FOREST_HELMET = REGISTRY.register("aljin_forest_helmet", () -> new AljinHelmet("aljin_forest_helmet"));
    public static final RegistryObject<Item> ALJIN_SLATE_HELMET = REGISTRY.register("aljin_slate_helmet", () -> new AljinHelmet("aljin_slate_helmet"));
    public static final RegistryObject<Item> ALJIN_SAND_HELMET = REGISTRY.register("aljin_sand_helmet", () -> new AljinHelmet("aljin_sand_helmet"));
    public static final RegistryObject<Item> GORKA3_LEGGINGS = REGISTRY.register("gorka3_leggings", Gorka3Leggings::new);
    public static final RegistryObject<Item> MED21_CHEST = REGISTRY.register("med21_chest", MED21Chest::new);
    public static final RegistryObject<Item> T21_HELMET = REGISTRY.register("t21_helmet", T21Helmet::new);
    public static final RegistryObject<Item> FAST_HELMET = REGISTRY.register("fast_helmet", FASTHelmet::new);
    public static final RegistryObject<Item> SNIPER21_HELMET = REGISTRY.register("sniper21_helmet", Sniper21Helmet::new);
    public static final RegistryObject<Item> PANTS21 = REGISTRY.register("pants21", Pants21::new);
    public static final RegistryObject<Item> MSV_PANTS = REGISTRY.register("msv_pants", MSVPants::new);
    public static final RegistryObject<Item> DESERT07_HELMET = REGISTRY.register("desert07_helmet", Desert07Helmet::new);
    public static final RegistryObject<Item> DESERT07_CHEST = REGISTRY.register("desert07_chest", Desert07Chest::new);
    public static final RegistryObject<Item> DESERT07_PANTS = REGISTRY.register("desert07_pants", Desert07Pants::new);
    public static final RegistryObject<Item> OCEAN07_HELMET = REGISTRY.register("ocean07_helmet", Ocean07Helmet::new);
    public static final RegistryObject<Item> OCEAN07_CHEST = REGISTRY.register("ocean07_chest", Ocean07Chest::new);
    public static final RegistryObject<Item> OCEAN07_PANTS = REGISTRY.register("ocean07_pants", Ocean07Pants::new);
    public static final RegistryObject<Item> KR06_HELMET = REGISTRY.register("kr06_helmet", KR06Helmet::new);
    public static final RegistryObject<Item> KR06_CHEST = REGISTRY.register("kr06_chest", KR06Chest::new);
    public static final RegistryObject<Item> KR06_PANTS = REGISTRY.register("kr06_pants", KR06Pants::new);
    public static final RegistryObject<Item> JUNGLE07_HELMET = REGISTRY.register("jungle07_helmet", Jungle07Helmet::new);
    public static final RegistryObject<Item> JUNGLE07_CHEST = REGISTRY.register("jungle07_chest", Jungle07Chest::new);
    public static final RegistryObject<Item> JUNGLE07_PANTS = REGISTRY.register("jungle07_pants", Jungle07Pants::new);
    public static final RegistryObject<Item> JUNGLE07_MEDIC_HELMET = REGISTRY.register("jungle07_medic_helmet", Jungle07MedicHelmet::new);
    public static final RegistryObject<Item> JUNGLE07_MEDIC_CHEST = REGISTRY.register("jungle07_medic_chest", Jungle07MedicChest::new);
    public static final RegistryObject<Item> JUNGLE07_MEDIC_PANTS = REGISTRY.register("jungle07_medic_pants", Jungle07MedicPants::new);
    public static final RegistryObject<Item> UKRAINIAN_SOLDIER_HELMET = REGISTRY.register("ukrainian_soldier_helmet", UkrainianSoldierHelmet::new);
    public static final RegistryObject<Item> UKRAINIAN_SOLDIER_CHEST = REGISTRY.register("ukrainian_soldier_chest", UkrainianSoldierChest::new);
    public static final RegistryObject<Item> UKRAINIAN_SOLDIER_PANTS = REGISTRY.register("ukrainian_soldier_pants", UkrainianSoldierPants::new);
    public static final RegistryObject<Item> CHINESE_DESERT_HELMET = REGISTRY.register("chinese_desert_helmet", ChineseDesertHelmet::new);
    public static final RegistryObject<Item> CHINESE_DESERT_CHEST = REGISTRY.register("chinese_desert_chest", ChineseDesertChest::new);
    public static final RegistryObject<Item> CHINESE_DESERT_PANTS = REGISTRY.register("chinese_desert_pants", ChineseDesertPants::new);
    public static final RegistryObject<Item> RUSSIAN_SOLDIER_HELMET = REGISTRY.register("russian_soldier_helmet", RussianSoldierHelmet::new);
    public static final RegistryObject<Item> RUSSIAN_SOLDIER_CHEST = REGISTRY.register("russian_soldier_chest", RussianSoldierChest::new);
    public static final RegistryObject<Item> RUSSIAN_SOLDIER_PANTS = REGISTRY.register("russian_soldier_pants", RussianSoldierPants::new);

    public static final RegistryObject<Item> PVS_14 = goggles("pvs_14", 1);
    public static final RegistryObject<Item> PVS_31A = goggles("pvs_31a", 2);
    public static final RegistryObject<Item> GPNVG_18 = goggles("gpnvg_18", 4);

    private static RegistryObject<Item> goggles(String id, int lenses) {
        return REGISTRY.register(id, () -> new NightVisionGogglesItem(id, lenses));
    }

    public static final RegistryObject<Item> TERRORIST_SPAWN_EGG = REGISTRY.register("terrorist_spawn_egg",
        () -> new ForgeSpawnEggItem(() -> ModEntities.TERRORIST.get(), -11584987, -14014413, new Item.Properties()));
    public static final RegistryObject<Item> TERRORIST_SNIPER_SPAWN_EGG = REGISTRY.register("terrorist_sniper_spawn_egg",
        () -> new ForgeSpawnEggItem(ModEntities.TERRORIST_SNIPER, 0x505746, 0xb89767, new Item.Properties()));
    public static final RegistryObject<Item> TERRORIST_ANTI_TANK_SPAWN_EGG = REGISTRY.register("terrorist_anti_tank_spawn_egg",
        () -> new ForgeSpawnEggItem(ModEntities.TERRORIST_ANTI_TANK, 0x836340, 0xb74b33, new Item.Properties()));
    public static final RegistryObject<Item> TERRORIST_ANTI_AIR_SPAWN_EGG = REGISTRY.register("terrorist_anti_air_spawn_egg",
        () -> new ForgeSpawnEggItem(ModEntities.TERRORIST_ANTI_AIR, 0x3c4850, 0x82bbb8, new Item.Properties()));
    public static final RegistryObject<Item> TERRORIST_DRIVER_SPAWN_EGG = REGISTRY.register("terrorist_driver_spawn_egg",
        () -> new ForgeSpawnEggItem(ModEntities.TERRORIST_DRIVER, 0x292b30, 0xe9a94e, new Item.Properties()));
    public static final RegistryObject<Item> TERRORIST_BOMBER_SPAWN_EGG = REGISTRY.register("terrorist_bomber_spawn_egg",
        () -> new ForgeSpawnEggItem(ModEntities.TERRORIST_BOMBER, 0x382f28, 0xe2472f, new Item.Properties()));
    public static final RegistryObject<Item> TERRORIST_PILOT_SPAWN_EGG = REGISTRY.register("terrorist_pilot_spawn_egg",
        () -> new ForgeSpawnEggItem(ModEntities.TERRORIST_PILOT, 0x293644, 0x8ed7ee, new Item.Properties()));
    public static final RegistryObject<Item> CIVILIAN_MALE_SPAWN_EGG = REGISTRY.register("civilian_male_spawn_egg",
        () -> new ForgeSpawnEggItem(ModEntities.CIVILIAN_MALE, 0x386075, 0xF0B566, new Item.Properties()));
    public static final RegistryObject<Item> CIVILIAN_FEMALE_SPAWN_EGG = REGISTRY.register("civilian_female_spawn_egg",
        () -> new ForgeSpawnEggItem(ModEntities.CIVILIAN_FEMALE, 0x9E5746, 0xFFDEA2, new Item.Properties()));
    public static final RegistryObject<Item> PEACEKEEPER_SPAWN_EGG = REGISTRY.register("peacekeeper_spawn_egg", PeacekeeperSpawnEgg::new);
    // Keep existing stacks and commands valid. Only the biome-aware egg is listed in the tab.
    public static final Map<PeacekeeperEntity.Uniform, RegistryObject<Item>> PEACEKEEPER_EGGS =
            new EnumMap<>(PeacekeeperEntity.Uniform.class);
    static {
        for (var uniform : PeacekeeperEntity.Uniform.values()) {
            PEACEKEEPER_EGGS.put(uniform, REGISTRY.register(uniform.id + "_spawn_egg", () ->
                    new ForgeSpawnEggItem(ModEntities.PEACEKEEPERS.get(uniform), uniform.color,
                            uniform.helmet ? 0x48ADE5 : 0xE2D7B1, new Item.Properties())));
        }
    }
    public static final RegistryObject<Item> UN_HELMET = REGISTRY.register("un_helmet", UNHelmet::new);

    public static final RegistryObject<Item> SPRAY_CAN = REGISTRY.register("spray_can", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> CLUSTER_CHARGE = REGISTRY.register("cluster_charge", () -> new ClusterChargeItem(new Item.Properties()));
    public static final RegistryObject<Item> R6_DRONE = REGISTRY.register("r6_drone", () -> new R6DroneDeployerItem(new Item.Properties()));
    public static final RegistryObject<Item> ATTACK_DRONE = REGISTRY.register("attack_drone", () -> new AttackDroneDeployerItem(new Item.Properties()));
    public static final RegistryObject<Item> IR_LASER_POINTER = REGISTRY.register("ir_laser_pointer",
            () -> new InfraredItem(InfraredItem.Mode.POINTER));
    public static final RegistryObject<Item> IR_LASER_LIGHT = REGISTRY.register("ir_laser_light",
            () -> new InfraredItem(InfraredItem.Mode.ILLUMINATOR));
    public static final RegistryObject<Item> IR_STROBE = REGISTRY.register("ir_strobe", InfraredStrobeItem::new);
    public static final RegistryObject<Item> SIGNAL_FLARE = REGISTRY.register("signal_flare",
            () -> new SignalFlareItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> SIGNAL_GUN = REGISTRY.register("signal_gun",
            () -> new SignalGunItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> TOOL_GUN = REGISTRY.register("tool_gun",
            () -> new Item(new Item.Properties().stacksTo(1)));
    /** 便携电台只保留物品和立体模型。 */
    public static final RegistryObject<Item> RADIO = REGISTRY.register("radio",
            () -> new RadioItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> KEVLAR = REGISTRY.register("kevlar", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> KV1_DEPLOYER = REGISTRY.register("kv1", KV1Deployer::new);
    public static final RegistryObject<Item> PAK40_DEPLOYER = REGISTRY.register("pak40", Pak40Deployer::new);

    /** 附加装甲套件：右键可安装附加装甲的载具，最大生命值 +10%，安装后消耗 */
    public static final RegistryObject<Item> ADDON_ARMOR_KIT = REGISTRY.register("addon_armor_kit",
            () -> new AddonArmorKitItem(new Item.Properties().stacksTo(16)));
    /** 附加装甲拆卸套件：右键已安装附加装甲的载具拆下，并把套件回收进背包 */
    
    // ---- 1.21.1 同步过来的护甲（Ade3 / Haom / Honf / Juaw / Sawkm1） ----
    public static final RegistryObject<Item> ADE3_HELMET = REGISTRY.register("ade3_helmet", () -> new Ade3Helmet());
    public static final RegistryObject<Item> ADE3_CHEST = REGISTRY.register("ade3_chest", () -> new Ade3Chest());
    public static final RegistryObject<Item> ADE3_PANTS = REGISTRY.register("ade3_pants", () -> new Ade3Pants());
    public static final RegistryObject<Item> HAOM_HELMET = REGISTRY.register("haom_helmet", () -> new HaomHelmet());
    public static final RegistryObject<Item> HAOM_CHEST = REGISTRY.register("haom_chest", () -> new HaomChest());
    public static final RegistryObject<Item> HAOM_PANTS = REGISTRY.register("haom_pants", () -> new HaomPants());
    public static final RegistryObject<Item> HONF_HELMET = REGISTRY.register("honf_helmet", () -> new HonfHelmet());
    public static final RegistryObject<Item> HONF_CHEST = REGISTRY.register("honf_chest", () -> new HonfChest());
    public static final RegistryObject<Item> HONF_PANTS = REGISTRY.register("honf_pants", () -> new HonfPants());
public static final RegistryObject<Item> USA_ARMY_HELMET = REGISTRY.register("usa_army_helmet", () -> new UsaArmyHelmet());
public static final RegistryObject<Item> USA_ARMY_CHEST = REGISTRY.register("usa_army_chest", () -> new UsaArmyChest());
public static final RegistryObject<Item> USA_ARMY_PANTS = REGISTRY.register("usa_army_pants", () -> new UsaArmyPants());
    public static final RegistryObject<Item> JUAW_HELMET = REGISTRY.register("juaw_helmet", () -> new JuawHelmet());
    public static final RegistryObject<Item> JUAW_CHEST = REGISTRY.register("juaw_chest", () -> new JuawChest());
    public static final RegistryObject<Item> JUAW_PANTS = REGISTRY.register("juaw_pants", () -> new JuawPants());
    public static final RegistryObject<Item> SAWKM1_HELMET = REGISTRY.register("sawkm1_helmet", () -> new Sawkm1Helmet());
    public static final RegistryObject<Item> SAWKM1_CHEST = REGISTRY.register("sawkm1_chest", () -> new Sawkm1Chest());
    public static final RegistryObject<Item> SAWKM1_PANTS = REGISTRY.register("sawkm1_pants", () -> new Sawkm1Pants());
public static final RegistryObject<Item> BRITISH_SOLDIER_HELMET = REGISTRY.register("british_soldier_helmet", () -> new BritishSoldierHelmet());
public static final RegistryObject<Item> BRITISH_SOLDIER_CHEST = REGISTRY.register("british_soldier_chest", () -> new BritishSoldierChest());
public static final RegistryObject<Item> BRITISH_SOLDIER_PANTS = REGISTRY.register("british_soldier_pants", () -> new BritishSoldierPants());
public static final RegistryObject<Item> GM_HELMET = REGISTRY.register("gm_helmet", () -> new GmHelmet());
public static final RegistryObject<Item> GM_CHEST = REGISTRY.register("gm_chest", () -> new GmChest());
public static final RegistryObject<Item> GM_PANTS = REGISTRY.register("gm_pants", () -> new GmPants());
public static final RegistryObject<Item> UKRAINE_SOLDIER_HELMET = REGISTRY.register("ukraine_soldier_helmet", () -> new UkraineSoldierHelmet());
public static final RegistryObject<Item> UKRAINE_SOLDIER_CHEST = REGISTRY.register("ukraine_soldier_chest", () -> new UkraineSoldierChest());
public static final RegistryObject<Item> UKRAINE_SOLDIER_PANTS = REGISTRY.register("ukraine_soldier_pants", () -> new UkraineSoldierPants());
    public static final RegistryObject<Item> ADDON_ARMOR_REMOVAL_KIT = REGISTRY.register("addon_armor_removal_kit",
            () -> new AddonArmorRemovalKitItem(new Item.Properties().stacksTo(1)));

}
