package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.resource.model.VehicleModelReloadListener;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.utils.EngineSmokeBones;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 让 superb 的 v2 模型烘焙「认得」{@code EngineSmoke_*} 骨骼。
 *
 * <p>superb 的载具模型烘焙（{@code VehicleModelReloadListener#apply}）：
 * <pre>
 *   BakerOptions.ofAnimationFile(anim).withPreservedBoneRegexes(PATTERNS)
 * </pre>
 * 只有「被动画驱动」或「命中 PARTERNS 白名单」的骨骼会保留成运行时骨骼（有 {@code BoneDefinition}、
 * 可按名字取姿态与 pivot）；其余骨骼会被<b>折叠</b>成父骨骼上的一坨顶点，
 * 名字还在（{@code queryTransform}）但拿不到 pivot —— 对「在骨骼位置喷粒子」来说等于废了。
 *
 * <p>所以这里不改 superb 的源码，只在它的白名单<b>传参</b>上追加一条：
 * <pre>
 *   (?i)^EngineSmoke_.*
 * </pre>
 * 于是任何载具 geo 里名为 {@code EngineSmoke_*} 的骨骼都会自动保留为运行时骨骼，
 * 剩下的事情交给 {@link EngineSmokeBones}。
 *
 * <p>{@code require = 0}：万一将来 superb 换了写法，这里静默失效，只是没有排气粒子，
 * 不会因为注入失败把游戏拖崩（{@link EngineSmokeBones} 里对这种情况有一次 WARN 提示）。
 */
@Mixin(value = VehicleModelReloadListener.class, remap = false)
public class VehicleModelBonePatternMixin {

    /** 只在第一次烘焙时打一条日志（每次资源重载/进入世界都会走这里） */
    private static boolean dragonrise$logged;

    /** 载具二级骨骼物理（背包、箱子、多节鞭状天线、多节柔性伪装网及通用二级物理前缀）烘焙保留白名单。 */
    private static final String SECONDARY_MOTION_BONE_REGEX =
            "(?i)^(bag\\d*.*|box\\d*.*|antenna_.*|camo_.*|weizhuangwang.*|sway_.*|cloth_.*|whip_.*|rattle_.*|pendulum_.*)$";

    @ModifyArg(
            method = "apply",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/github/mcmodderanchor/simplebedrockmodel/v2/common/model/baked/BakerOptions;"
                            + "withPreservedBoneRegexes(Ljava/util/Set;)"
                            + "Lcom/github/mcmodderanchor/simplebedrockmodel/v2/common/model/baked/BakerOptions;"
            ),
            index = 0,
            require = 0,
            remap = false
    )
    private Set<String> dragonrise$preserveEngineSmokeBones(Set<String> original) {
        if (!dragonrise$logged) {
            dragonrise$logged = true;
            Dragonrise_reforge.LOGGER.info(
                    "[VehicleModelBonePattern] 已接入 superb 载具烘焙白名单：EngineSmoke + SecondaryMotion （原 {} 条规则）",
                    original.size());
        }
        Set<String> merged = new LinkedHashSet<>(original);
        merged.add(EngineSmokeBones.BONE_PATTERN_REGEX);
        merged.add(SECONDARY_MOTION_BONE_REGEX);
        return merged;
    }
}
