# ZTZ99A 低速转向突增速排查与 Mixin 修复方案

适用版本为 Minecraft 1.20.1、SuperbWarfare 0.8.10 快照 `09d1ba306e`。本文记录诊断与拟议修复，尚未注入游戏。

## 问题来源

玩家反馈 99A 在约 30 km/h 以下前进时，一打方向就会突然提速。当前最值得验证的原因是 **内侧履带主动减速被当作落地回弹，导致内外侧驱动力不再抵消**。当前依赖 JAR 已复现控制器进入这个分支。是否足以解释游戏中的全部增速，还要测量车体速度和接触冲量。

相关上游源码位于 `superb/src/main/kotlin/com/atsuishio/superbwarfare/physics/tracked/`。按一次物理步的运行顺序排查。

1. **差速形成。** `TrackedDriveController.kt:219–285` 根据油门和方向计算左右目标。外侧加速受 `Accel` 限制，内侧减速受更大的 `Brake` 限制。打满方向时两边的变化不对称。
2. **平均速度补偿。** `AnimatedBeltRuntime.kt:776–780` 在平地也传入 `unilateralDrive = true`。`TrackedDriveController.kt:297–359` 在单侧限速之后，对两侧加上同一个补偿量。平均目标仍能保持每步增加 `Accel × dt`，外侧目标却可以增加得更多。若内侧能正常制动，这个分配本身并不能证明车体超加速。
3. **回弹误判。** `TrackedContactDrive.kt:346–371` 在前进时检查 `measuredFullSpeedMps - targetSpeedMps > 0.22`。这里比较的是完整轮底速度和当前目标。转向刚开始，车体还没转过来，内侧目标已经下降。即使没有俯仰，两者也可能相差超过 0.22 m/s。
4. **内侧制动力受限。** 同一方法又拿去除俯仰的侧速和满油门稳态目标比较。低速时内侧可能同时高于当前目标、低于稳态目标。此时即使在平地也能返回 `+1`。`AnimatedBeltRuntime.kt:901–914` 将其交给 `setDriveDirection`，反向摩擦界按 `0.03` 限制。外侧仍在驱动，内侧可能无法产生足够的制动冲量。这个比例描述求解器边界，不能直接当成实际制动力损失。

**为什么低速更明显？** 差速系数在 7.2 至 36 km/h 之间从 100% 降至 52%。超过 36 km/h 且 `abs(rawRise) <= 0.06` 时，`AnimatedBeltRuntime.kt:961–972` 还会对路径牵引目标单独限幅。该限制只覆盖路径牵引。源码中没有 30 km/h 的硬切换点。近期统一的 `PivotSpeed = 3.5` 可能使现象更明显，目前没有证据说明某次调参引入了这个问题。

## 控制器复现

采用 [99A 传动配置](../src/main/resources/data/dragonrise_reforge/sbw/vehicles/ztz99a.json)，初速 20 km/h，满油门，60 Hz，平地，无俯仰。参数为 `Accel = 1.4791945223`、`Brake = 6.5`、`MaxSpeed = 14.5833333333`、`PivotSpeed = 3.5`。

用 `Controller.resolve` 的未通电分支将左右初始速度同步到车速。随后每步向两侧反馈上一步左右目标的平均值，模拟偏航尚未建立的短暂阶段。取 `slopeEngaged = false`，将完整侧速与去俯仰侧速设为相同，再调用 `driveGroupDirection`。

| 输入 | 外侧目标减当前侧速 m/s | 内侧目标减当前侧速 m/s | 平均目标减车速 m/s | 内侧模式 |
|---|---:|---:|---:|---|
| 直行第 1 步 | +0.0247 | +0.0247 | +0.0247 | 0，双向 |
| 满舵第 1 步 | +0.0911 | −0.0418 | +0.0247 | 0，双向 |
| 满舵第 5 步 | +0.3571 | −0.3078 | +0.0247 | +1，单向 |

第 5 步的 0.3571 是目标与反馈的差值，不能乘 60 当作车体实际加速度。此测试未模拟地面接触、偏航或悬挂。

## 第一版 Mixin

建议先只修正内侧的回弹判定，保留原有差速和扭矩。先用 ZTZ99A 验证，再扩大至本包其他履带载具。

- 在本模组 `mixin` 包新增 `TrackedTurnDriveMixin`，注册到 `dragonrise_reforge.mixins.json` 的公共 `mixins` 列表。目标类为 `AnimatedBeltRuntime`，使用 `remap = false`。通过运行时绑定到的载具 ID 限定作用域。若无法确认归属，直接保留原结果。不要按质量或扭矩猜车型。
- 在 `prepareDrive` 内对下列调用使用 MixinExtras 的 `@WrapOperation`，设置 `require = 1`。先调用原方法一次，再决定是否将结果改为 0。用外层方法参数读取驾驶命令，通过 `@Shadow` 读取当前实例的 `currentDemand`。无需跨车辆共享状态。
- 已用当前依赖的 `javap -p -c` 核对以下 JVM 签名。升级时重新检查 Kotlin 的模块名后缀与方法描述符。

```text
prepareDrive(Lcom/atsuishio/superbwarfare/physics/tracked/TrackedDriveCommand;)Z
Lcom/atsuishio/superbwarfare/physics/tracked/TrackedContactDrive;driveGroupDirection$superbwarfare(Lcom/atsuishio/superbwarfare/physics/tracked/TrackedDriveController$DriveState;DDDZD)I
```

调用参数依次为接收实例、驱动状态、当前侧目标、稳态侧目标、去俯仰侧速、是否处于坡面过渡、完整侧速。以下为前进工况的伪代码，速度单位为 m/s。

```text
mode = original.call(receiver, state, target, steady, measured, slopeEngaged, full)
if !inScope || mode != 1 || state != DRIVE || slopeEngaged: return mode
if !command.powered || command.brake || command.throttle <= 0.15: return mode
if abs(command.steer) <= 0.10 || !finite(target, steady, measured, full): return mode

outer = max(currentDemand.leftSteadySpeedMps, currentDemand.rightSteadySpeedMps)
innerSlowing = steady < outer - 0.0001 && target < measured - 0.0001
if innerSlowing && abs(full - measured) <= 0.22: return 0
return mode
```

这里用同一侧两种测速之差估计俯仰影响。0.22 沿用上游数值作为首轮试验阈值，但比较对象已变，需要通过落地测试校准。返回 0 恢复双向摩擦，仍保留原来的侧速目标。原地转向、倒车、制动、直行、真实坡面和明显俯仰均走原逻辑。

## 验证与后续判断

1. **控制器回归。** 重放上表并交换左右方向。预期第 5 步内侧由 +1 变为 0，左右目标值完全不变。增加真实俯仰、坡面、零油门和倒车样本，确认原结果保持不变。
2. **服务端实车对照。** 同一平地分别以 10、20、30、36、40 km/h 持续按 W，再按 A 或 D 一秒。每组对照同速直行与关闭补丁的转弯。按物理步记录车体水平速度、车头方向速度、偏航角速度、两侧目标与实测速度、左右纵向冲量、`slopeEngaged`、原始和最终模式。重点检查转向后前 0.5 秒，比较连续 0.1 秒窗口内的速度增量和转弯半径。
3. **排除误因。** 若增速出现时内侧从未进入单向模式，或还原双向摩擦后增速依旧，继续查路径牵引与测速反馈。若只有 HUD 跳速而服务端水平速度稳定，检查客户端插值和速度显示。不要据控制器结果直接判定已修复。
4. **必要时再改平均速度补偿。** 平地按 `common = (L + R) / 2` 和 `split = (L - R) / 2` 分开处理。仅当遥测显示平均目标受侧速反馈抬高时，用车体纵向实测速加 `Accel × dt` 限制前进平均目标，再保留差速重建两侧目标。同步核对控制器内部速度状态，避免下一步继续积累偏差。不要分别强压两侧到同一加速上限，以免削弱转向。
5. **回归边界。** 验证起步、松开方向键、连续左右切换、坡面起步、越坎落地、原地转向和倒车。若转向半径明显变大、落地急刹或爬坡出现卡顿，关闭该 Mixin 并保留原传动配置做对照。
