package com.redabysslucia.dragonrise_reforge.init;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.item.*;
import com.redabysslucia.dragonrise_reforge.item.armor.*;
import com.redabysslucia.dragonrise_reforge.items.IedItem;
import com.redabysslucia.dragonrise_reforge.items.PhoneItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public class ModItems {

    public static final DeferredRegister<Item> REGISTRY = DeferredRegister.create(Registries.ITEM, Dragonrise_reforge.MODID);

    public static void register(IEventBus eventBus) {
        REGISTRY.register(eventBus);
    }

    public static final DeferredHolder<Item, Item> TAB_ICON = REGISTRY.register("tab_icon", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> SF_TAB_ICON = REGISTRY.register("sf_tab_icon", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> SOC_TAB_ICON = REGISTRY.register("soc_tab_icon", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> WW2_TAB_ICON = REGISTRY.register("ww2_tab_icon", () -> new Item(new Item.Properties()));

    /** 附加装甲套件：右键受支持的载具即可为它安装附加装甲（最大生命值 +10%） */
    public static final DeferredHolder<Item, Item> ADDON_ARMOR_KIT = REGISTRY.register("addon_armor_kit",
            () -> new AddonArmorKitItem(new Item.Properties().stacksTo(16)));

    /** 附加装甲拆卸套件：右键已安装附加装甲的载具拆下，并把套件回收进背包 */
    public static final DeferredHolder<Item, Item> ADDON_ARMOR_REMOVAL_KIT = REGISTRY.register("addon_armor_removal_kit",
            () -> new AddonArmorRemovalKitItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Item, Item> MISC_ICON = REGISTRY.register("misc_icon", () -> new Item(new Item.Properties()));

    public static final DeferredHolder<Item, Item> MK19_DEPLOYER = REGISTRY.register("mk19", MK19Deployer::new);
    public static final DeferredHolder<Item, Item> BOFORS_40MM_L70_DEPLOYER = REGISTRY.register("bofors_40mm_l70",
            () -> new FixedGunDeployer(ModEntities.BOFORS_40MM_L70));
    public static final DeferredHolder<Item, Item> DCA_BOFORS_UPGRADE_DEPLOYER = REGISTRY.register("dca_bofors_upgrade",
            () -> new FixedGunDeployer(ModEntities.DCA_BOFORS_UPGRADE));
    public static final DeferredHolder<Item, Item> DCA_FK20_2_20MM_DEPLOYER = REGISTRY.register("dca_fk20_2_20mm",
            () -> new FixedGunDeployer(ModEntities.DCA_FK20_2_20MM));
    public static final DeferredHolder<Item, Item> FAGOT_DEPLOYER = REGISTRY.register("fagot",
            () -> new FixedGunDeployer(ModEntities.FAGOT));
    public static final DeferredHolder<Item, Item> FH70_155MM_DEPLOYER = REGISTRY.register("fh70_155mm",
            () -> new FixedGunDeployer(ModEntities.FH70_155MM));
    public static final DeferredHolder<Item, Item> HOWZ_M101_105MM_L27_DEPLOYER = REGISTRY.register("howz_m101_105mm_l27",
            () -> new FixedGunDeployer(ModEntities.HOWZ_M101_105MM_L27));
    public static final DeferredHolder<Item, Item> HOWZ_MOD56_105MM_DEPLOYER = REGISTRY.register("howz_mod56_105mm",
            () -> new FixedGunDeployer(ModEntities.HOWZ_MOD56_105MM));
    public static final DeferredHolder<Item, Item> MILAN_F1_DEPLOYER = REGISTRY.register("milan_f1",
            () -> new FixedGunDeployer(ModEntities.MILAN_F1));
    public static final DeferredHolder<Item, Item> TAMPELLA_120MM_DEPLOYER = REGISTRY.register("tampella_120mm",
            () -> new FixedGunDeployer(ModEntities.TAMPELLA_120MM));
    public static final DeferredHolder<Item, Item> HJ8_DEPLOYER = REGISTRY.register("hj8", HJ8Deployer::new);
    public static final DeferredHolder<Item, Item> R9M133_DEPLOYER = REGISTRY.register("9m133", R9M133Deployer::new);
    public static final DeferredHolder<Item, Item> IED = REGISTRY.register("ied", IedItem::new);
    public static final DeferredHolder<Item, Item> PHONE = REGISTRY.register("phone", PhoneItem::new);
    public static final DeferredHolder<Item, Item> ZU23_DEPLOYER = REGISTRY.register("zu23", ZU23Deployer::new);
    public static final DeferredHolder<Item, Item> qjz89_DEPLOYER = REGISTRY.register("qjz89", qjz89Deployer::new);
    public static final DeferredHolder<Item, Item> DSHK_DEPLOYER = REGISTRY.register("dshk", DSHKDeployer::new);
    public static final DeferredHolder<Item, Item> SPG9_DEPLOYER = REGISTRY.register("spg9", SPG9Deployer::new);
    public static final DeferredHolder<Item, Item> M2_DEPLOYER = REGISTRY.register("m2", M2Deployer::new);
    public static final DeferredHolder<Item, Item> SHIELD_DEPLOYER = REGISTRY.register("shield", SHIELDDeployer::new);
    public static final DeferredHolder<Item, Item> AMMO_SUPPLY_STATION_DEPLOYER = REGISTRY.register("ammo_supply_station", AmmoSupplyStationDeployer::new);
    public static final DeferredHolder<Item, Item> GENERATOR_DEPLOYER = REGISTRY.register("generator_deployer", GeneratorDeployer::new);
    public static final DeferredHolder<Item, Item> CN21 = REGISTRY.register("cn21", CN21::new);
    public static final DeferredHolder<Item, Item> CNCHEST = REGISTRY.register("cnchest", CNchest::new);
    public static final DeferredHolder<Item, Item> CNFAST = REGISTRY.register("cnfast", CNfast::new);
    public static final DeferredHolder<Item, Item> MSV_CHEST = REGISTRY.register("msv_chest", MSVChest::new);
    public static final DeferredHolder<Item, Item> GORKA3 = REGISTRY.register("gorka3", Gorka3::new);
    public static final DeferredHolder<Item, Item> ALJIN_HELMET = REGISTRY.register("aljin_helmet", AljinHelmet::new);
    public static final DeferredHolder<Item, Item> GORKA3_LEGGINGS = REGISTRY.register("gorka3_leggings", Gorka3Leggings::new);
    public static final DeferredHolder<Item, Item> MED21_CHEST = REGISTRY.register("med21_chest", MED21Chest::new);
    public static final DeferredHolder<Item, Item> T21_HELMET = REGISTRY.register("t21_helmet", T21Helmet::new);
    public static final DeferredHolder<Item, Item> FAST_HELMET = REGISTRY.register("fast_helmet", FASTHelmet::new);
    public static final DeferredHolder<Item, Item> SNIPER21_HELMET = REGISTRY.register("sniper21_helmet", Sniper21Helmet::new);
    public static final DeferredHolder<Item, Item> PANTS21 = REGISTRY.register("pants21", Pants21::new);
    public static final DeferredHolder<Item, Item> MSV_PANTS = REGISTRY.register("msv_pants", MSVPants::new);
    public static final DeferredHolder<Item, Item> DESERT07_HELMET = REGISTRY.register("desert07_helmet", Desert07Helmet::new);
    public static final DeferredHolder<Item, Item> DESERT07_CHEST = REGISTRY.register("desert07_chest", Desert07Chest::new);
    public static final DeferredHolder<Item, Item> DESERT07_PANTS = REGISTRY.register("desert07_pants", Desert07Pants::new);
    public static final DeferredHolder<Item, Item> OCEAN07_HELMET = REGISTRY.register("ocean07_helmet", Ocean07Helmet::new);
    public static final DeferredHolder<Item, Item> OCEAN07_CHEST = REGISTRY.register("ocean07_chest", Ocean07Chest::new);
    public static final DeferredHolder<Item, Item> OCEAN07_PANTS = REGISTRY.register("ocean07_pants", Ocean07Pants::new);
    public static final DeferredHolder<Item, Item> KR06_HELMET = REGISTRY.register("kr06_helmet", KR06Helmet::new);
    public static final DeferredHolder<Item, Item> KR06_CHEST = REGISTRY.register("kr06_chest", KR06Chest::new);
    public static final DeferredHolder<Item, Item> KR06_PANTS = REGISTRY.register("kr06_pants", KR06Pants::new);
    public static final DeferredHolder<Item, Item> JUNGLE07_HELMET = REGISTRY.register("jungle07_helmet", Jungle07Helmet::new);
    public static final DeferredHolder<Item, Item> JUNGLE07_CHEST = REGISTRY.register("jungle07_chest", Jungle07Chest::new);
    public static final DeferredHolder<Item, Item> JUNGLE07_PANTS = REGISTRY.register("jungle07_pants", Jungle07Pants::new);
    public static final DeferredHolder<Item, Item> JUNGLE07_MEDIC_HELMET = REGISTRY.register("jungle07_medic_helmet", Jungle07MedicHelmet::new);
    public static final DeferredHolder<Item, Item> JUNGLE07_MEDIC_CHEST = REGISTRY.register("jungle07_medic_chest", Jungle07MedicChest::new);
    public static final DeferredHolder<Item, Item> JUNGLE07_MEDIC_PANTS = REGISTRY.register("jungle07_medic_pants", Jungle07MedicPants::new);
    public static final DeferredHolder<Item, Item> UKRAINIAN_SOLDIER_HELMET = REGISTRY.register("ukrainian_soldier_helmet", UkrainianSoldierHelmet::new);
    public static final DeferredHolder<Item, Item> UKRAINIAN_SOLDIER_CHEST = REGISTRY.register("ukrainian_soldier_chest", UkrainianSoldierChest::new);
    public static final DeferredHolder<Item, Item> UKRAINIAN_SOLDIER_PANTS = REGISTRY.register("ukrainian_soldier_pants", UkrainianSoldierPants::new);
    public static final DeferredHolder<Item, Item> CHINESE_DESERT_HELMET = REGISTRY.register("chinese_desert_helmet", ChineseDesertHelmet::new);
    public static final DeferredHolder<Item, Item> CHINESE_DESERT_CHEST = REGISTRY.register("chinese_desert_chest", ChineseDesertChest::new);
    public static final DeferredHolder<Item, Item> CHINESE_DESERT_PANTS = REGISTRY.register("chinese_desert_pants", ChineseDesertPants::new);
    public static final DeferredHolder<Item, Item> RUSSIAN_SOLDIER_HELMET = REGISTRY.register("russian_soldier_helmet", RussianSoldierHelmet::new);
    public static final DeferredHolder<Item, Item> RUSSIAN_SOLDIER_CHEST = REGISTRY.register("russian_soldier_chest", RussianSoldierChest::new);
    public static final DeferredHolder<Item, Item> RUSSIAN_SOLDIER_PANTS = REGISTRY.register("russian_soldier_pants", RussianSoldierPants::new);
    public static final DeferredHolder<Item, Item> BRITISH_SOLDIER_HELMET = REGISTRY.register("british_soldier_helmet", BritishSoldierHelmet::new);
    public static final DeferredHolder<Item, Item> BRITISH_SOLDIER_CHEST = REGISTRY.register("british_soldier_chest", BritishSoldierChest::new);
    public static final DeferredHolder<Item, Item> BRITISH_SOLDIER_PANTS = REGISTRY.register("british_soldier_pants", BritishSoldierPants::new);
    public static final DeferredHolder<Item, Item> GM_HELMET = REGISTRY.register("gm_helmet", GmHelmet::new);
    public static final DeferredHolder<Item, Item> GM_CHEST = REGISTRY.register("gm_chest", GmChest::new);
    public static final DeferredHolder<Item, Item> GM_PANTS = REGISTRY.register("gm_pants", GmPants::new);
    public static final DeferredHolder<Item, Item> UKRAINE_SOLDIER_HELMET = REGISTRY.register("ukraine_soldier_helmet", UkraineSoldierHelmet::new);
    public static final DeferredHolder<Item, Item> UKRAINE_SOLDIER_CHEST = REGISTRY.register("ukraine_soldier_chest", UkraineSoldierChest::new);
    public static final DeferredHolder<Item, Item> UKRAINE_SOLDIER_PANTS = REGISTRY.register("ukraine_soldier_pants", UkraineSoldierPants::new);
    public static final DeferredHolder<Item, Item> USA_ARMY_HELMET = REGISTRY.register("usa_army_helmet", UsaArmyHelmet::new);
    public static final DeferredHolder<Item, Item> USA_ARMY_CHEST = REGISTRY.register("usa_army_chest", UsaArmyChest::new);
    public static final DeferredHolder<Item, Item> USA_ARMY_PANTS = REGISTRY.register("usa_army_pants", UsaArmyPants::new);
    public static final DeferredHolder<Item, Item> HAOM_HELMET = REGISTRY.register("haom_helmet", HaomHelmet::new);
    public static final DeferredHolder<Item, Item> HAOM_CHEST = REGISTRY.register("haom_chest", HaomChest::new);
    public static final DeferredHolder<Item, Item> HAOM_PANTS = REGISTRY.register("haom_pants", HaomPants::new);
    public static final DeferredHolder<Item, Item> JUAW_HELMET = REGISTRY.register("juaw_helmet", JuawHelmet::new);
    public static final DeferredHolder<Item, Item> JUAW_CHEST = REGISTRY.register("juaw_chest", JuawChest::new);
    public static final DeferredHolder<Item, Item> JUAW_PANTS = REGISTRY.register("juaw_pants", JuawPants::new);
    public static final DeferredHolder<Item, Item> ADE3_HELMET = REGISTRY.register("ade3_helmet", Ade3Helmet::new);
    public static final DeferredHolder<Item, Item> ADE3_CHEST = REGISTRY.register("ade3_chest", Ade3Chest::new);
    public static final DeferredHolder<Item, Item> ADE3_PANTS = REGISTRY.register("ade3_pants", Ade3Pants::new);
    public static final DeferredHolder<Item, Item> SAWKM1_HELMET = REGISTRY.register("sawkm1_helmet", Sawkm1Helmet::new);
    public static final DeferredHolder<Item, Item> SAWKM1_CHEST = REGISTRY.register("sawkm1_chest", Sawkm1Chest::new);
    public static final DeferredHolder<Item, Item> SAWKM1_PANTS = REGISTRY.register("sawkm1_pants", Sawkm1Pants::new);
    public static final DeferredHolder<Item, Item> HONF_HELMET = REGISTRY.register("honf_helmet", HonfHelmet::new);
    public static final DeferredHolder<Item, Item> HONF_CHEST = REGISTRY.register("honf_chest", HonfChest::new);
    public static final DeferredHolder<Item, Item> HONF_PANTS = REGISTRY.register("honf_pants", HonfPants::new);

    public static final DeferredHolder<Item, Item> TERRORIST_SPAWN_EGG = REGISTRY.register("terrorist_spawn_egg",
        () -> new SpawnEggItem(ModEntities.TERRORIST.get(), -11584987, -14014413, new Item.Properties()));
    public static final DeferredHolder<Item, Item> UN_HELMET = REGISTRY.register("un_helmet", UNHelmet::new);

    public static final DeferredHolder<Item, Item> SPRAY_CAN = REGISTRY.register("spray_can", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> CLUSTER_CHARGE = REGISTRY.register("cluster_charge", () -> new ClusterChargeItem(new Item.Properties()));
    public static final DeferredHolder<Item, Item> R6_DRONE = REGISTRY.register("r6_drone", () -> new R6DroneDeployerItem(new Item.Properties()));
    public static final DeferredHolder<Item, Item> ATTACK_DRONE = REGISTRY.register("attack_drone", () -> new AttackDroneDeployerItem(new Item.Properties()));
    public static final DeferredHolder<Item, Item> SIGNAL_FLARE = REGISTRY.register("signal_flare",
            () -> new SignalFlareItem(new Item.Properties().stacksTo(16)));
    public static final DeferredHolder<Item, Item> SIGNAL_GUN = REGISTRY.register("signal_gun",
            () -> new SignalGunItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> KEVLAR = REGISTRY.register("kevlar", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> KV1_DEPLOYER = REGISTRY.register("kv1", KV1Deployer::new);
    public static final DeferredHolder<Item, Item> PAK40_DEPLOYER = REGISTRY.register("pak40", Pak40Deployer::new);

}
