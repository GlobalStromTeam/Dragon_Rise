# ZTZ99A 与 ZBL08 平路机动标定 · SuperbWarfare 0.8.10

目标来自 Squad 英文 Wiki：[ZTZ99A](https://squad.fandom.com/wiki/ZTZ99A)、[ZBL08](https://squad.fandom.com/wiki/ZBL08)。EngineInfo.MaxForwardSpeedRate 和 MaxBackwardSpeedRate 分别取对应 km/h ÷ 72。不做分段或坡速拟合。

## ZBL08：75% 限速、2 秒达到 20%、15 秒接近限速

资料基准 113 km/h，游戏前进限速 84.75 km/h，倒车限速保持 17 km/h。60 Hz 简化模拟：2 秒 16.95 km/h，15 秒 84.64 km/h。参数与公式见[现代轮式载具标定表](modern-wheel-mobility.md)。

## ZTZ99A 平路机动

前进限速按 70 km/h 的 75% 取 52.5 km/h，倒车目标 13 km/h。起步 3 秒达到 10.5 km/h，匀加速约 15 秒达到限速。车体转向与速度参数见[坦克与早期车辆标定表](tank-mobility.md)。
