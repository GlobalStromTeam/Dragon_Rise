package com.redabysslucia.dragonrise_reforge.client.audio;

/**
 * 单辆载具的「发动机转速 → 音高」映射参数（纯数据 + 纯函数，不引任何 Minecraft 类型，可脱离游戏单测）。
 *
 * <p>核心约定（履带默认值）：
 * <ul>
 *   <li>怠速 {@code 1000} 转 ↔ 音高 {@code 0.7}；</li>
 *   <li>最高 {@code 3000} 转 ↔ 音高 {@code 1.2}；</li>
 *   <li>6 个前进挡 + 1 个倒挡，挡位边界按该车 {@code EngineInfo.MaxForwardSpeedRate} 换算出的顶速等分。</li>
 * </ul>
 *
 * <p>转速曲线（每挡内线性，**换挡一律掉到 {@code shiftDownRpm}**）：
 * <pre>
 *   span        = 顶速 / 前进挡数
 *   该挡底速    = span × 挡序号               // 1 挡 0、2 挡 span、3 挡 2×span …
 *   该挡顶速    = 该挡底速 + span
 *   档内进度    = (车速 − 该挡底速) / span
 *   转速        = 落点 + (3000 − 落点) × 档内进度
 *   落点        = 1 挡/倒挡 → 怠速；其余挡 → shiftDownRpm + (挡序−1) × shiftDownRpmStep
 *   再与「怠速 + 油门×{@code throttleRpmBoost}」取大，并夹在 [怠速, 最高] 内
 * </pre>
 * 也就是换挡落点**以 {@code shiftDownRpm}(1500) 为基准逐挡抬高**：
 * 6 挡车配 step=225 时落点是 1500 / 1725 / 1950 / 2175 / 2400（对应 2~6 挡），
 * 每挡仍然从落点爬到 3000，换挡瞬间砸回落点，掉幅 1500 → 600 逐挡收窄。
 *
 * @param idleRpm          怠速转速
 * @param maxRpm           最高转速（红线）
 * @param forwardGears     前进挡数
 * @param reverseGears     倒挡数，决定倒挡转速曲线到顶的车速（= 一个前进挡跨度的 reverseGears 倍）
 * @param pitchIdle        怠速对应音高（履带默认 0.7；离 Minecraft 的 0.5 下限还有余量，
 *                         转向把转速压到怠速以下时音高能继续往下探）
 * @param pitchMax         最高转速对应音高（履带默认 1.2）
 * @param throttleRpmBoost 停车时油门能抬起的转速上限（空挡轰油）
 * @param shiftDownRpm     换挡落点基准（默认 1500），2 挡落在这一档
 * @param shiftDownRpmStep 挡位每升一挡落点抬高多少（默认 225）；0 = 所有挡都落在基准
 * @param steerDroop       满舵时红线区间被吃掉多少（默认 0.35，即 3000 转掉到 2300）；0 = 转向不影响转速
 * @param steerSpeedFloor  怠速时的转向速度倍率（默认 0.25，即低转比红线慢 4 倍）；1 = 转速不影响转向
 * @param sound            引擎循环音的事件 id；{@code null} 表示按传动类型走内置默认
 */
public record VehicleAudioSpec(
        float idleRpm,
        float maxRpm,
        int forwardGears,
        int reverseGears,
        float pitchIdle,
        float pitchMax,
        float throttleRpmBoost,
        float shiftDownRpm,
        float shiftDownRpmStep,
        float steerDroop,
        float steerSpeedFloor,
        String sound) {

    /** {@code MaxForwardSpeedRate}（格/tick）→ km/h：20 tick/s × 3.6，再乘 0.85 的实际达成率 */
    /**
     * 把 {@code MaxForwardSpeedRate}（格/tick）换算成实际稳态车速（km/h）。
     *
     * <p>系数来自 SBW 源码 {@code VehicleEngineUtils.trackEngine}（wheelEngine 同）：
     * <pre>
     *   每 tick: deltaMovement += view * 0.15 * targetSpeed * power
     *   地面摩擦: deltaMovement *= f0,  f0 = 0.54 + 0.25 * |v̂ · view|
     * </pre>
     * 稳态解 {@code v = 0.15 * f0 / (1 - f0) * targetSpeed * power}；
     * 正中直行时 f0 = 0.79 → 系数 **0.5643**。
     * （旧值用的 0.85 是早期估的，会让转速表只到 2000 —— 车其实跑不到那么快。）
     */
    public static final double RATE_TO_KMH = 20.0 * 3.6 * 0.5643;
    /** 没有 EngineInfo 时的兜底顶速（km/h） */
    public static final double FALLBACK_TOP_KMH = 52.0;

    /**
     * 满舵时「怠速段」额外掉的比例：1000 转 → 820 转。
     * 与 {@link #steerDroop} 独立叠加，保证**原地转向**（车速 0、转速≈怠速）也掉转、也变调。
     */
    public static final float IDLE_STEER_DROOP = 0.18f;
    /**
     * 音高映射允许向下探到怠速以下的深度（t 的下限），否则「转向把转速压到怠速以下」听不出来。
     * 0.7 的音高锚点 + 0.20 的负向余量 → 最低 0.60，仍在 Minecraft 的 0.5 下限之上。
     */
    private static final float PITCH_NEGATIVE_SPAN = 0.20f;

    /** 爬坡降挡：坡度低于这个值不降挡（10%） */
    public static final double CLIMB_DEADZONE = 0.10;
    /** 爬坡降挡：坡度达到这个值降满档（40%） */
    public static final double CLIMB_FULL = 0.40;
    /** 爬坡降挡：最多降几挡 */
    public static final int CLIMB_MAX_DOWN_SHIFT = 2;

    /**
     * 坡度 → 应该往下压几挡。上坡时压挡位，同一车速下转速自然被顶高。
     *
     * @param slope 坡度（垂直速度 / 水平速度，0.25 = 25% 坡；下坡为负 → 返回 0）
     * @return 0 ~ {@link #CLIMB_MAX_DOWN_SHIFT}
     */
    public static int climbDownShift(double slope) {
        if (!(slope > CLIMB_DEADZONE)) {
            return 0;
        }
        double climb = Math.min(1.0, (slope - CLIMB_DEADZONE) / (CLIMB_FULL - CLIMB_DEADZONE));
        return (int) Math.round(climb * CLIMB_MAX_DOWN_SHIFT);
    }

    /** 履带默认：1000~3000 转，6 前 1 倒，0.7~1.2 音高，音效 tank_engine_high */
    public static final VehicleAudioSpec TRACK = new VehicleAudioSpec(
            1000f, 3000f, 6, 1, 0.7f, 1.2f, 600f, 1500f, 225f, 0.35f, 0.25f,
            "dragonrise_reforge:tank_engine_high");

    /** 轮式默认：800~7000 转，5 前 1 倒，音高锚点同上；音效统一用 3057 这条循环 */
    public static final VehicleAudioSpec WHEEL = new VehicleAudioSpec(
            800f, 7000f, 5, 1, 0.7f, 1.2f, 600f, 1500f, 225f, 0.30f, 0.30f,
            "dragonrise_reforge:wheel_engine_3057");

    public VehicleAudioSpec {
        if (!(maxRpm > idleRpm)) {
            throw new IllegalArgumentException("max_rpm 必须大于 idle_rpm");
        }
        if (forwardGears < 1) {
            throw new IllegalArgumentException("forward_gears 至少为 1");
        }
        if (reverseGears < 0) {
            throw new IllegalArgumentException("reverse_gears 不能为负");
        }
        if (!(pitchMax > 0f) || !(pitchIdle > 0f)) {
            throw new IllegalArgumentException("音高必须为正数");
        }
        if (throttleRpmBoost < 0f) {
            throttleRpmBoost = 0f;
        }
        // 换挡落点夹在 [怠速, 最高] 之间；配错也不会让曲线倒挂
        shiftDownRpm = Math.max(idleRpm, Math.min(maxRpm, shiftDownRpm));
        shiftDownRpmStep = Math.max(0f, shiftDownRpmStep);
        steerDroop = Math.max(0f, Math.min(1f, steerDroop));
        steerSpeedFloor = Math.max(0.05f, Math.min(1f, steerSpeedFloor));
    }

    // ------------------------------------------------------------------ 纯函数

    /** 顶速（km/h）。{@code MaxForwardSpeedRate} 为 0 或缺失时用 {@link #FALLBACK_TOP_KMH}。 */
    public static double topKmh(float maxForwardSpeedRate) {
        double kmh = maxForwardSpeedRate * RATE_TO_KMH;
        return kmh > 1.0 ? kmh : FALLBACK_TOP_KMH;
    }

    /** 一个前进挡跨越的车速（km/h）。 */
    public float gearSpan(double topKmh) {
        return (float) (Math.max(1.0, topKmh) / this.forwardGears);
    }

    /** 车速 → 挡位序号（0 起）。倒挡恒为 0。 */
    public int gearFor(double absKmh, double topKmh, boolean reverse) {
        if (reverse) {
            return 0;
        }
        double span = Math.max(0.5, gearSpan(topKmh));
        int gear = (int) Math.floor(absKmh / span);
        return Math.max(0, Math.min(this.forwardGears - 1, gear));
    }

    /**
     * 车速 + 挡位 + 油门 → 转速。
     *
     * <pre>
     *   scale = max(车速进度, 油门)        // 任一拉满就到顶
     *   rpm   = 落点 + (红线 - 落点) × scale
     * </pre>
     * 油门踩死时任何挡位都能拉到红线（1 挡原地也能到 3000），不再被"这挡的车速进度"卡住。
     */
    public float rpmFor(double absKmh, double topKmh, int gear, boolean reverse, float power) {
        double span = Math.max(0.5, gearSpan(topKmh));
        double gearBottom = reverse ? 0.0 : span * Math.max(0, gear);
        double gearTop = reverse ? span * Math.max(1, this.reverseGears) : gearBottom + span;

        double lower = shiftDownRpmFor(gear, reverse);

        double progress = clamp((absKmh - gearBottom) / Math.max(1.0e-3, gearTop - gearBottom), 0.0, 1.0);
        double throttle = clamp(Math.max(0f, Math.min(1.2f, power)), 0.0, 1.0);

        // 油门踩满 → 任何挡位都能拉到红线，不受"这挡的车速进度"限制。
        // 取两者最大值而不是加权：加权会让 1 挡原地地板油永远停在 (落点 + 45% 区间)。
        double scale = Math.max(progress, throttle);

        double rpm = lower + (this.maxRpm - lower) * scale;
        return (float) clamp(rpm, this.idleRpm, this.maxRpm);
    }

    /**
     * 第 {@code gear} 挡的换挡落点：以 {@link #shiftDownRpm} 为基准，每升一挡加 {@link #shiftDownRpmStep}。
     * 1 挡与倒挡从怠速起步。
     */
    public float shiftDownRpmFor(int gear, boolean reverse) {
        if (reverse || gear <= 0) {
            return this.idleRpm;
        }
        float lower = this.shiftDownRpm + (gear - 1) * this.shiftDownRpmStep;
        // 顶部留 100 转余量，保证锯齿不会被压平
        float ceiling = Math.max(this.idleRpm, this.maxRpm - 100f);
        return Math.min(lower, ceiling);
    }

    /** 转速 → 音高，线性锚定 idle→pitchIdle、max→pitchMax，并夹进 Minecraft 合法的 0.5~2.0。 */
    public float pitchFor(float rpm) {
        // t 允许取负：转向把转速压到怠速以下时音高跟着下探（1000→0.70，820 转→0.655）
        float t = (float) clamp((rpm - this.idleRpm) / (this.maxRpm - this.idleRpm),
                -PITCH_NEGATIVE_SPAN, 1.0);
        float pitch = this.pitchIdle + t * (this.pitchMax - this.pitchIdle);
        return (float) clamp(pitch, 0.5, 2.0);
    }

    /**
     * 转速 → 转向速度倍率：怠速时只用 {@link #steerSpeedFloor}，红线时 1.0，中间线性。
     *
     * <p>物理依据：履带车的转向靠转向机构/液压泵吃发动机功率，转速低时转得慢；
     * 这里把它做成 0.25（怠速）→ 1.0（红线）的倍率，直接乘在 {@code EngineInfo.SteeringSpeed} 上。
     */
    public float steerSpeedFactor(float rpm) {
        float norm = norm(rpm);
        return this.steerSpeedFloor + (1f - this.steerSpeedFloor) * norm;
    }

    /**
     * 施加转向负载。两段叠加：
     * <ul>
     *   <li>怠速段：固定掉 {@link #IDLE_STEER_DROOP}（1000 → 820），原地转向也有效；</li>
     *   <li>怠速以上：按 {@link #steerDroop} 掉（3000 → 2300）。</li>
     * </ul>
     * 下限锁在 {@code idle × (1 − IDLE_STEER_DROOP)}，不会一直往下掉。
     *
     * @param rpm   转向前的转速
     * @param steer 转向强度 0~1（0 = 直行，1 = 满舵）
     */
    public float applySteerLoad(float rpm, float steer) {
        if (this.steerDroop <= 0f || steer <= 0f) {
            return rpm;
        }
        float s = Math.min(1f, steer);
        float idleDrop = this.idleRpm * IDLE_STEER_DROOP * s;
        float runningDrop = Math.max(0f, rpm - this.idleRpm) * this.steerDroop * s;
        float floor = this.idleRpm * (1f - IDLE_STEER_DROOP);
        return Math.max(floor, rpm - idleDrop - runningDrop);
    }

    /** 转速归一化（0 = 怠速，1 = 红线），给 HUD/诊断用。 */
    public float norm(float rpm) {
        return (float) clamp((rpm - this.idleRpm) / (this.maxRpm - this.idleRpm), 0.0, 1.0);
    }

    /** 挡名：倒挡 {@code R1..Rn}，前进挡 {@code 1..n}。 */
    public String gearName(int gear, boolean reverse) {
        return reverse ? "R" + (gear + 1) : String.valueOf(gear + 1);
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
