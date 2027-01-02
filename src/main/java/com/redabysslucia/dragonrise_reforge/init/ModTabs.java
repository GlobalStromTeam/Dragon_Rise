package com.redabysslucia.dragonrise_reforge.init;

import com.atsuishio.superbwarfare.item.container.ContainerBlockItem;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.rhythm.dragon_vehicle_deployer.DragonVehicleDeployer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

@SuppressWarnings("unused")
public class ModTabs {
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Dragonrise_reforge.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MBT_TAB = TABS.register("dragonrise_reforge",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("item_group.dragonrise_reforge.title"))
                    .icon(() -> new ItemStack(ModItems.TAB_ICON.get()))
                    .displayItems((param, output) -> {
                        //中国 坦克
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZTZ99A.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZTZ99AH.get()));
//                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZTZ99BH.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZTQ15.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.VT4A1.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.VT4B.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZTZ59A.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.TYPE100.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZTD05.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZTZ96A.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZBD05.get()));
                        //中国 装甲车辆
                        output.accept(ContainerBlockItem.createInstance(ModEntities.TYPE92B.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.VN20.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZSL92.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZBD04A.get()));
                        //中国 装甲车辆（ZSD-89A 两种构型）
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZSD89A.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZSD89A_COVERED.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZBL08.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZLT_11.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.CSK181.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.CM34.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZSL10.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.HJ8.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.R9M133.get()));
                        //中国 防空
                        output.accept(ContainerBlockItem.createInstance(ModEntities.AA625E.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.SX1.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MV3.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MV3_ARMED.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MV3_SUPPLY.get()));
                        //中国 直升机
                        output.accept(ContainerBlockItem.createInstance(ModEntities.Z10A.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.Z10ME.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.Z20.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.Z9.get()));
                        //中国 固定翼
                        output.accept(ContainerBlockItem.createInstance(ModEntities.J20.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.J20VTOL.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.J35.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.J16.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.J15T.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.J11.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.J10C.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.J10.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.JF17.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.J8.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.Q5.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.SHUANGWEIXIE.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.DGSW_MK_L2.get()));

                        //俄罗斯 坦克
                        output.accept(ContainerBlockItem.createInstance(ModEntities.PT_76B.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.T10M.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.T55A.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.T62_OBR67.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.T62M.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.T80U.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.T90MH.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.T80.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.T80B.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.T72B3.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.CHONMAHO5.get()));
                        //俄罗斯 装甲车辆
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BMD_1.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BMD_2.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BMD_3.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BTR_D.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BTR_60.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BTR_80.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.GTMU_1D.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MTLB.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BMPT72.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BMP3.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BMD4M.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.R2S25M.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.PROJECT640.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.KAMAZ_TYPHOON.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.SBA60K2.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.AKM.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BRDM2.get()));
                        //俄罗斯 车辆
                        output.accept(ContainerBlockItem.createInstance(ModEntities.URAL4320_ZU23.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.URAL4320.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.URAL4320_SUPPLY.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.SPG9.get()));
                        //俄罗斯 防空
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MTLB_STRELA10.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.S75_DVINA.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.S2S38.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.TUNGUSKA.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZSU234.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZU23.get()));
                        //俄罗斯 直升机
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MI4.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MI8.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.KA50.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MI24V.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MI24P.get()));
                        //俄罗斯 固定翼
                        output.accept(ContainerBlockItem.createInstance(ModEntities.SU25.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.SU24M.get()));

                        //美国 坦克
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M1A2SEPV2.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M1A2SEPV1.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M1A1HC.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M10BOOKER.get()));
                        //美国 装甲车辆
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M106.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.AAV7A1.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.AAVC7C1.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M3A3.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M113.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M1126.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M1128.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M1296.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M270.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.HUMVEE.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.HUMVEETOW.get()));
                        //美国 轻型车辆
                        output.accept(ContainerBlockItem.createInstance(ModEntities.FAVA.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MK19.get()));
                        //美国 直升机
                        output.accept(ContainerBlockItem.createInstance(ModEntities.AH64.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.AH1F.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.UH60.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.CH53E.get()));
                        //美国 固定翼
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MV22B.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.F35B.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.AC130.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.F14.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.F15E.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.F16C.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.AV8B.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.FA18E.get()));

                        //法国 地面载具
                        output.accept(ContainerBlockItem.createInstance(ModEntities.AMX_30B.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.AMX_10P.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.VAB.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.AMX56.get()));
                        //法国 直升机
                        output.accept(ContainerBlockItem.createInstance(ModEntities.EC665.get()));
                        //法国 固定翼
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MIRAGE2000.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.REFALE.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.REFALEAA.get()));

                        //德国 地面载具
                        output.accept(ContainerBlockItem.createInstance(ModEntities.LEOPARD_1.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M48GA2_448_EDGE.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.PUMA.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.LUCHS_A1.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MARDER_1A1_MILAN_F1.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MARDER_1A2_MILAN_F1.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M109G.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.TPZ1_FUCHS.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.WIESEL_MK20.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.WIESEL_TOW.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.DAIMLERBENZ_TYP1017.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ILTIS.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ILTIS_TRANS.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.UNIMOG_S_404.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MAN_KAT_6X6.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MAN_KAT_8X8_SUPPLY.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MAN_630_L2AE_SUPPLY.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.L1A2.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.LEOPARD2A4.get()));
                        //德国 防空
                        output.accept(ContainerBlockItem.createInstance(ModEntities.FLARAKPZ1.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.PAK40.get()));

                        //英国 地面载具
                        output.accept(ContainerBlockItem.createInstance(ModEntities.CHALLENGER_1_MK3.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.CHIEFTAIN_MK10.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MCV_80_WARRIOR.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.CHALLENGER_DS.get()));

                        //瑞典 坦克
                        output.accept(ContainerBlockItem.createInstance(ModEntities.STRV103.get()));
                        //瑞典 自行火炮
                        //output.accept(ContainerBlockItem.createInstance(ModEntities.BKAN1C.get()));
                        //瑞典 装甲车辆
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BV206.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.CV90.get()));
                        //瑞典 固定翼
                        output.accept(ContainerBlockItem.createInstance(ModEntities.JAS39E.get()));

                        //欧洲 直升机
                        output.accept(ContainerBlockItem.createInstance(ModEntities.NH90.get()));

                        //韩国 坦克
                        output.accept(ContainerBlockItem.createInstance(ModEntities.K1A1.get()));

                        //以色列 装甲车辆及防空
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MERKAVA_MK1.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MERKAVA_MK2.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MERKAVA_MK3.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.NAMER_30.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.EITAN.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.SPYDER_AIO.get()));
                        //轻型车辆
                        output.accept(ContainerBlockItem.createInstance(ModEntities.KARAK_640.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.KARAK_640_COMMANDER.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.KARAK_640_MILAN_F1.get()));
                        //巴西 固定翼
                        output.accept(ContainerBlockItem.createInstance(ModEntities.EMB314.get()));
                        //虚构/特殊
                        output.accept(ContainerBlockItem.createInstance(ModEntities.TJGC.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.HYR0.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.CYBORG_TANK.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.DARKBEAR.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.SILVERHAND_MK_IV.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BTR90.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.SU30SM.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.JH7.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZSD05.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MERKAVA_MK4.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MIG29M.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.EF2000.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.SHIELD.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.SPACEBAG.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.TEST.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.CAV.get()));
                        //乌克兰 车辆
                        output.accept(ContainerBlockItem.createInstance(ModEntities.KOZAK5.get()));
                        //中国 民用/娱乐
                        output.accept(ContainerBlockItem.createInstance(ModEntities.WLHGZU23.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.WLSC.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.PZBJY.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.TOYOTASEIKI.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.motuo.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.SANTANA.get()));
                        //自动炮塔
                        output.accept(ContainerBlockItem.createInstance(ModEntities.NPDS114.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.NPDS514.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.NPDS810.get()));
//                      output.accept(ContainerBlockItem.createInstance(ModEntities.SD905.get()));
                        //架空工程船
                        output.accept(ContainerBlockItem.createInstance(ModEntities.syy651.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.IK_LOCUST.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.IK_FIGHTCAT.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.LEOPARD2A7.get()));
                    }
                    ).build()
    );

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> WW2_TAB = TABS.register("ww2_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("item_group.dragonrise_reforge.ww2title"))
                    .icon(() -> new ItemStack(ModItems.WW2_TAB_ICON.get()))
                    .displayItems((param, output) -> {
                        //苏联 坦克
                        output.accept(ContainerBlockItem.createInstance(ModEntities.IS2.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.T3485.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.KV1.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.T3476.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.KV2.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.T26B.get()));
                        //苏联 装甲车辆
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BA10.get()));
                        //苏联 固定翼
                        output.accept(ContainerBlockItem.createInstance(ModEntities.IL2M3.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.YAK3.get()));
                        //苏联 火箭炮
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BM13N.get()));

                        //德国 固定翼
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BF109G2.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.BF109G6.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.JU87B2.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.JU87_POD.get()));
                        //德国 坦克
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MAUS.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.TIGER.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.PANZER4.get()));

                        //美国 坦克
                        output.accept(ContainerBlockItem.createInstance(ModEntities.PERSHING.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M4A2105.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M4A2.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.M3Stuart.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.LVT.get()));
                        //美国 登陆艇
                        output.accept(ContainerBlockItem.createInstance(ModEntities.LCM.get()));
                        //美国 固定翼
                        output.accept(ContainerBlockItem.createInstance(ModEntities.P51D.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.F4U.get()));

                        //英国 坦克
                        output.accept(ContainerBlockItem.createInstance(ModEntities.COMET.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.CHURCHILL_VII.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.MARKV.get()));
                        //英国 固定翼
                        output.accept(ContainerBlockItem.createInstance(ModEntities.SPITFIRE_MK9.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.CAMEL.get()));

                        //日本 固定翼
                        output.accept(ContainerBlockItem.createInstance(ModEntities.A6M2.get()));
                        //日本 坦克
                        output.accept(ContainerBlockItem.createInstance(ModEntities.type97Q.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.type97.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.type3.get()));
                        //output.accept(ContainerBlockItem.createInstance(ModEntities.BKAN1C.get()));
                        output.accept(ContainerBlockItem.createInstance(ModEntities.ZSD89A_COVERED.get()));

                    }
                    ).build()
    );

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MISC_TAB = TABS.register("misc_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("item_group.dragonrise_reforge.misc_tab.title"))
                    .icon(() -> new ItemStack(ModItems.MISC_ICON.get()))
                    .displayItems((param, output) -> {
                        output.accept(ModItems.MK19_DEPLOYER.get());
                        //土制遥控炸弹 / 男孩牌手机（官方 C4 与起爆器的换皮）
                        output.accept(ModItems.IED.get());
                        output.accept(ModItems.PHONE.get());
                        output.accept(ModItems.ZU23_DEPLOYER.get());
                        output.accept(ModItems.HJ8_DEPLOYER.get());
                        output.accept(ModItems.BOFORS_40MM_L70_DEPLOYER.get());
                        output.accept(ModItems.DCA_BOFORS_UPGRADE_DEPLOYER.get());
                        output.accept(ModItems.DCA_FK20_2_20MM_DEPLOYER.get());
                        output.accept(ModItems.FAGOT_DEPLOYER.get());
                        output.accept(ModItems.FH70_155MM_DEPLOYER.get());
                        output.accept(ModItems.HOWZ_M101_105MM_L27_DEPLOYER.get());
                        output.accept(ModItems.HOWZ_MOD56_105MM_DEPLOYER.get());
                        output.accept(ModItems.MILAN_F1_DEPLOYER.get());
                        output.accept(ModItems.TAMPELLA_120MM_DEPLOYER.get());
                        output.accept(ModItems.R9M133_DEPLOYER.get());
                        output.accept(ModItems.qjz89_DEPLOYER.get());
                        output.accept(ModItems.DSHK_DEPLOYER.get());
                        output.accept(ModItems.M2_DEPLOYER.get());
                        output.accept(ModItems.SPG9_DEPLOYER.get());
                        output.accept(ModItems.SHIELD_DEPLOYER.get());
                        output.accept(ModItems.AMMO_SUPPLY_STATION_DEPLOYER.get());
                        output.accept(DragonVehicleDeployer.VEHICLE_DEPLOYER_BLOCK_ITEM.get());
                        output.accept(ModItems.CNCHEST.get());
                        output.accept(ModItems.CN21.get());
                        output.accept(ModItems.CNFAST.get());
                        output.accept(ModItems.MSV_CHEST.get());
                        output.accept(ModItems.ALJIN_HELMET.get());
                        output.accept(ModItems.GORKA3.get());
                        output.accept(ModItems.GORKA3_LEGGINGS.get());
                        output.accept(ModItems.MED21_CHEST.get());
                        output.accept(ModItems.T21_HELMET.get());
                        output.accept(ModItems.FAST_HELMET.get());
                        output.accept(ModItems.SNIPER21_HELMET.get());
                        output.accept(ModItems.PANTS21.get());
                        output.accept(ModItems.MSV_PANTS.get());
                        output.accept(ModItems.DESERT07_HELMET.get());
                        output.accept(ModItems.DESERT07_CHEST.get());
                        output.accept(ModItems.DESERT07_PANTS.get());
                        output.accept(ModItems.OCEAN07_HELMET.get());
                        output.accept(ModItems.OCEAN07_CHEST.get());
                        output.accept(ModItems.OCEAN07_PANTS.get());
                        output.accept(ModItems.UN_HELMET.get());
                        output.accept(ModItems.KR06_HELMET.get());
                        output.accept(ModItems.KR06_CHEST.get());
                        output.accept(ModItems.KR06_PANTS.get());
                        output.accept(ModItems.JUNGLE07_HELMET.get());
                        output.accept(ModItems.JUNGLE07_CHEST.get());
                        output.accept(ModItems.JUNGLE07_PANTS.get());
                        output.accept(ModItems.JUNGLE07_MEDIC_HELMET.get());
                        output.accept(ModItems.JUNGLE07_MEDIC_CHEST.get());
                        output.accept(ModItems.JUNGLE07_MEDIC_PANTS.get());
                        output.accept(ModItems.UKRAINIAN_SOLDIER_HELMET.get());
                        output.accept(ModItems.UKRAINIAN_SOLDIER_CHEST.get());
                        output.accept(ModItems.UKRAINIAN_SOLDIER_PANTS.get());
                        output.accept(ModItems.CHINESE_DESERT_HELMET.get());
                        output.accept(ModItems.CHINESE_DESERT_CHEST.get());
                        output.accept(ModItems.CHINESE_DESERT_PANTS.get());
                        output.accept(ModItems.RUSSIAN_SOLDIER_HELMET.get());
                        output.accept(ModItems.RUSSIAN_SOLDIER_CHEST.get());
                        output.accept(ModItems.RUSSIAN_SOLDIER_PANTS.get());
        output.accept(ModItems.BRITISH_SOLDIER_HELMET.get());
        output.accept(ModItems.BRITISH_SOLDIER_CHEST.get());
        output.accept(ModItems.BRITISH_SOLDIER_PANTS.get());
        output.accept(ModItems.GM_HELMET.get());
        output.accept(ModItems.GM_CHEST.get());
        output.accept(ModItems.GM_PANTS.get());
        output.accept(ModItems.UKRAINE_SOLDIER_HELMET.get());
        output.accept(ModItems.UKRAINE_SOLDIER_CHEST.get());
        output.accept(ModItems.UKRAINE_SOLDIER_PANTS.get());
        output.accept(ModItems.USA_ARMY_HELMET.get());
        output.accept(ModItems.USA_ARMY_CHEST.get());
        output.accept(ModItems.USA_ARMY_PANTS.get());
        output.accept(ModItems.HAOM_HELMET.get());
        output.accept(ModItems.HAOM_CHEST.get());
        output.accept(ModItems.HAOM_PANTS.get());
        output.accept(ModItems.JUAW_HELMET.get());
        output.accept(ModItems.JUAW_CHEST.get());
        output.accept(ModItems.JUAW_PANTS.get());
        output.accept(ModItems.ADE3_HELMET.get());
        output.accept(ModItems.ADE3_CHEST.get());
        output.accept(ModItems.ADE3_PANTS.get());
        output.accept(ModItems.SAWKM1_HELMET.get());
        output.accept(ModItems.SAWKM1_CHEST.get());
        output.accept(ModItems.SAWKM1_PANTS.get());
        output.accept(ModItems.HONF_HELMET.get());
        output.accept(ModItems.HONF_CHEST.get());
        output.accept(ModItems.HONF_PANTS.get());

//                        output.accept(ModItems.TERRORIST_SPAWN_EGG.get());
                        output.accept(ModItems.SPRAY_CAN.get());
                        output.accept(ModItems.CLUSTER_CHARGE.get());
                        output.accept(ModItems.R6_DRONE.get());
                        output.accept(ModItems.ATTACK_DRONE.get());
                        output.accept(ModItems.SIGNAL_FLARE.get());
                        output.accept(ModItems.SIGNAL_GUN.get());
                        output.accept(ModItems.KEVLAR.get());
                        output.accept(ModItems.PAK40_DEPLOYER.get());
//                        output.accept(ModItems.GENERATOR_DEPLOYER.get());
                    }
                    ).build()
    );
}