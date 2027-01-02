package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.init.ModDamageTypes;
import com.atsuishio.superbwarfare.item.gun.GunItem;
import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.atsuishio.superbwarfare.data.mob_guns.MobGunState;
import com.atsuishio.superbwarfare.entity.projectile.ProjectileEntity;
import com.atsuishio.superbwarfare.init.ModItems;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class TerroristTuningGameTests {
    private static final BlockPos AT = new BlockPos(7, 12, 10);

    private static int run(GameTestHelper test, String command) {
        var level = test.getLevel();
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(2)
                .withPosition(Vec3.atBottomCenterOf(test.absolutePos(AT))).withSuppressedOutput();
        return level.getServer().getCommands().performPrefixedCommand(source, command);
    }

    private static void merge(GameTestHelper test, TerroristEntity mob, String changes) {
        String cmd = "data merge entity " + mob.getStringUUID() + " {" + changes + "}";
        test.assertTrue(run(test, cmd) == 1, cmd);
    }

    private static TerroristEntity reload(GameTestHelper test, TerroristEntity npc) {
        var tag = npc.saveWithoutId(new CompoundTag());
        var copy = (TerroristEntity)npc.getType().create(test.getLevel());
        npc.discard();
        copy.load(tag);
        test.assertTrue(test.getLevel().addFreshEntity(copy), "Failed to rejoin");
        return copy;
    }

    @GameTest(template = "dr_sbw_floor", batch = "npc_tuning_commands")
    public static void commands(GameTestHelper test) {
        String selector = "@e[type=dragonrise_reforge:terrorist,tag=dr_demo,sort=nearest,limit=1]";
        test.assertTrue(run(test, "summon dragonrise_reforge:terrorist ~ ~ ~ {Tags:[\"dr_demo\"],DrSpreadMultiplier:0.5f,DrDamageMultiplier:2.0f,DrAvoidAircraft:0b}") == 1, "Summon");
        var mob = test.getLevel().getEntitiesOfClass(TerroristEntity.class,
                new net.minecraft.world.phys.AABB(test.absolutePos(AT)).inflate(2), m -> m.getTags().contains("dr_demo")).get(0);
        test.assertTrue(run(test, "data get entity " + selector + " DrSpreadMultiplier 100") == 50
                && run(test, "data get entity " + selector + " DrDamageMultiplier 100") == 200 && !mob.avoidsAircraft(), "Spawn values");
        var other = test.spawn(ModEntities.TERRORIST.get(), AT.east(2));
        mob.getPersistentData().putString("unrelated", "keep");
        var data = MobGunData.from(mob);
        data.gunData().ammo.set(0);
        data.gunData().save();
        MobGunState.INSTANCE.setAmmo(mob, 3);
        test.assertTrue(run(test, "data merge entity " + selector + " {DrSpreadMultiplier:0.0f,DrDamageMultiplier:0.5f,DrAvoidAircraft:1b}") == 1, "Merge");
        mob = reload(test, mob);
        test.assertTrue(mob.spreadMultiplier() == 0 && mob.damageMultiplier() == .5 && mob.avoidsAircraft()
                && other.spreadMultiplier() == 1 && other.damageMultiplier() == 1 && other.avoidsAircraft()
                && mob.getTags().contains("dr_demo") && mob.getPersistentData().getString("unrelated").equals("keep")
                && MobGunData.from(mob).gunData().ammo.get() == 0 && MobGunState.INSTANCE.ammo(mob) == 3, "NBT or ammo lost");
        merge(test, mob, "DrSpreadMultiplier:-2f,DrDamageMultiplier:2000f,DrAvoidAircraft:0b");
        test.assertTrue(mob.spreadMultiplier() == 0 && mob.damageMultiplier() == 100 && !mob.avoidsAircraft(), "Clamps");
        test.assertTrue(run(test, "data merge entity " + selector + " {DrSpreadMultiplier:1.0f,DrDamageMultiplier:1.0f,DrAvoidAircraft:1b}") == 1
                && run(test, "data get entity " + selector + " DrAvoidAircraft") == 1, "Reset");
        var old = mob.saveWithoutId(new CompoundTag());
        old.remove("DrAvoidAircraft");
        old.remove("DrDamageMultiplier");
        old.putFloat("DrSpreadMultiplier", Float.NaN);
        mob.load(old);
        test.assertTrue(mob.spreadMultiplier() == 1 && mob.damageMultiplier() == 1 && mob.avoidsAircraft(), "Legacy");
        mob.discard();
        other.discard();
        System.out.println("NBT summon, merge, read, reset, reload, isolation, ammo, invalid values OK");
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "npc_tuning_damage")
    public static void splitAndMelee(GameTestHelper test) {
        var npc = test.spawn(ModEntities.TERRORIST.get(), AT);
        var cow = test.spawn(EntityType.COW, AT.east(3));
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
        var bullet = new ProjectileEntity(test.getLevel()).shooter(npc).bypassArmorRate(.4f);
        for (float factor : new float[]{.5f, 2, 0, 1}) {
            merge(test, npc, "DrDamageMultiplier:" + factor + "f");
            cow.setHealth(500);
            bullet.performDamage(cow, 20, false);
            float split = 500 - cow.getHealth();
            cow.invulnerableTime = 0;
            cow.setHealth(500);
            cow.hurt(npc.damageSources().mobAttack(npc), 10);
            float melee = 500 - cow.getHealth();
            System.out.println("NBT damage factor=" + factor + " split=" + split + " melee=" + melee);
            test.assertTrue(Math.abs(split - 20 * factor) < .01 && Math.abs(melee - 10 * factor) < .01, "Damage " + factor);
        }
        merge(test, npc, "DrDamageMultiplier:0f");
        var player = AirRaidGameTests.player(test);
        cow.invulnerableTime = 0;
        cow.setHealth(500);
        cow.hurt(player.damageSources().playerAttack(player), 10);
        test.assertTrue(cow.getHealth() == 490, "Changed player output");
        AirRaidGameTests.remove(player);
        float hp = npc.getHealth();
        npc.hurt(cow.damageSources().mobAttack(cow), 5);
        test.assertTrue(npc.getHealth() < hp, "Disabled incoming damage");
        bullet.discard();
        npc.discard();
        cow.discard();
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "npc_tuning_vehicle")
    public static void vehicle(GameTestHelper test) {
        var npc = test.spawn(ModEntities.TERRORIST.get(), AT);
        var car = test.spawn(ModEntities.HUMVEE.get(), AT.east(10));
        var bullet = new ProjectileEntity(test.getLevel()).shooter(npc);
        bullet.setPos(npc.getEyePosition());
        var source = ModDamageTypes.causeGunFireAbsoluteDamage(test.getLevel().registryAccess(), bullet, npc);
        float base = 0;
        for (float factor : new float[]{1, .5f, 2, 0}) {
            if (factor != 1) merge(test, npc, "DrDamageMultiplier:" + factor + "f");
            float hp = car.getHealth();
            car.hurt(source, 10);
            float loss = hp - car.getHealth();
            if (factor == 1) base = loss;
            System.out.println("NBT vehicle factor=" + factor + " loss=" + loss);
            test.assertTrue(base > 0 && Math.abs(loss - base * factor) < .01, "Vehicle scaling " + loss);
        }
        bullet.discard();
        npc.discard();
        car.discard();
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "npc_tuning_blast")
    public static void explosion(GameTestHelper test) {
        var npc = test.spawn(ModEntities.TERRORIST_BOMBER.get(), AT);
        var cow = test.spawn(EntityType.COW, AT.east(10));
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        float base = 0;
        for (float factor : new float[]{1, .5f, 2, 0}) {
            if (factor != 1) merge(test, npc, "DrDamageMultiplier:" + factor + "f");
            cow.setHealth(1000);
            cow.invulnerableTime = 0;
            var charge = new IedEntity(ModEntities.IED.get(), test.getLevel());
            charge.setOwnerUUID(npc.getUUID());
            charge.setPos(cow.getBoundingBox().getCenter().add(1, 0, 0));
            charge.detonate();
            float loss = 1000 - cow.getHealth();
            if (factor == 1) base = loss;
            System.out.println("NBT blast factor=" + factor + " loss=" + loss);
            test.assertTrue(base > 0 && Math.abs(loss - base * factor) < .05, "Explosion scaling " + loss);
        }
        npc.discard();
        cow.discard();
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "npc_tuning_spread")
    public static void directions(GameTestHelper test) {
        var npc = test.spawn(ModEntities.TERRORIST.get(), AT);
        var target = test.spawn(EntityType.COW, AT.east(12));
        var goal = new InfantryCombatGoal(npc);
        var dirs = new java.util.ArrayList<Vec3>();
        for (int scale : new int[]{0, 0, 1, 2}) {
            if (npc.spreadMultiplier() != scale) merge(test, npc, "DrSpreadMultiplier:" + scale + "f");
            var data = InfantryFireGameTests.rifle(npc);
            var gun = data.gunData();
            goal.spreadRandom = RandomSource.create(dirs.size() == 1 ? 999 : 123);
            test.assertTrue(goal.fire(gun, data, target, npc.getEyePosition(), CombatSenses.aimPoint(target)), "No shot");
            var rounds = test.getLevel().getEntitiesOfClass(ProjectileEntity.class, npc.getBoundingBox().inflate(5),
                    p -> p.getOwner() == npc && !p.isRemoved());
            test.assertTrue(rounds.size() == 1, "Expected one live round, got " + rounds.size());
            var round = rounds.get(0);
            dirs.add(round.getDeltaMovement().normalize());
            round.discard();
        }
        double one = dirs.get(0).distanceTo(dirs.get(2)), two = dirs.get(0).distanceTo(dirs.get(3));
        System.out.println("NBT actual spread " + dirs + " errors=" + one + "/" + two);
        test.assertTrue(dirs.get(0).distanceTo(dirs.get(1)) < 1e-6 && one > 1e-6 && two > one * 1.9, "Spread");
        npc.discard();
        target.discard();
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "npc_tuning_air", timeoutTicks = 360)
    public static void cancelAirOrders(GameTestHelper test) {
        var player = AirRaidGameTests.player(test);
        var center = AirThreatGameTests.field(test);
        var plane = AirThreatGameTests.support(test, player, center);
        for (int x = -5; x <= 5; x++) for (int z = 7; z <= 22; z++)
            test.getLevel().setBlock(center.offset(x, 5, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
        var tank = AirThreatGameTests.tank(test);
        var driver = (TerroristEntity)tank.getActiveDriver();
        var npc = test.spawn(ModEntities.TERRORIST.get(), 4, 7, 9);
        var peer = test.spawn(ModEntities.TERRORIST_SNIPER.get(), 18, 7, 9);
        var state = new Object() { int off, on; };
        test.onEachTick(() -> {
            int now = npc.tickCount;
            if (state.off == 0 && npc.disperse.active() && peer.disperse.active() && driver.shelter.destination(driver, tank) != null) {
                state.off = now;
                merge(test, npc, "DrAvoidAircraft:0b");
                merge(test, driver, "DrAvoidAircraft:0b");
                test.assertTrue(!npc.disperse.active() && npc.getNavigation().isDone() && peer.disperse.active()
                        && driver.getVehicle() == tank && driver.shelter.destination(driver, tank) == null, "Immediate cancellation");
            } else if (state.off > 0 && state.on == 0) {
                test.assertTrue(!npc.disperse.active() && driver.shelter.destination(driver, tank) == null, "Avoidance restarted");
                if (now - state.off > 25) {
                    state.on = now;
                    merge(test, npc, "DrAvoidAircraft:1b");
                    merge(test, driver, "DrAvoidAircraft:1b");
                }
            }
            boolean resumed = state.on > 0 && npc.disperse.active() && driver.shelter.destination(driver, tank) != null;
            if (!resumed && now < 300) return;
            System.out.println("NBT air off=" + state.off + " on=" + state.on + " resumed=" + resumed + " tick=" + now);
            npc.discard();
            peer.discard();
            for (var crew : tank.getPassengers()) crew.discard();
            tank.discard();
            AirSupport.dismiss(plane);
            AirRaidGameTests.remove(player);
            test.assertTrue(resumed, "No air response after reset");
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "npc_mix_ground", timeoutTicks = 500)
    public static void antiTankSwitch(GameTestHelper test) { mixed(test, false); }

    @GameTest(template = "dr_sbw_floor", batch = "npc_mix_air", timeoutTicks = 500)
    public static void antiAirSwitch(GameTestHelper test) { mixed(test, true); }

    private static void mixed(GameTestHelper test, boolean air) {
        // Keep the flight path above neighbouring templates and wait for both
        // player sections to enter the live entity index before starting the clock.
        var start = AT.above(160);
        var field = new AirRaidGameTests.TestField(test, start);
        field.fill(-2, -1, -3, 30, -1, 14, Blocks.STONE);
        AirRaidGameTests.onLoadedRange(test, field.origin, field.origin.offset(24, 0, 7), field::close,
                () -> engagement(field, start, air));
    }

    private static Runnable engagement(AirRaidGameTests.TestField field, BlockPos start, boolean air) {
        var test = field.test;
        var foot = field.player;
        foot.setPos(Vec3.atBottomCenterOf(field.origin.east(9)));
        var pilot = AirRaidGameTests.player(test);
        pilot.setGameMode(GameType.CREATIVE);
        pilot.setPos(Vec3.atBottomCenterOf(field.origin.east(22).south(7)));
        var npc = test.spawn(air ? ModEntities.TERRORIST_ANTI_AIR.get() : ModEntities.TERRORIST_ANTI_TANK.get(), start);
        npc.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        merge(test, npc, "DrAvoidAircraft:0b,DrSpreadMultiplier:0f,DrDamageMultiplier:0.5f");
        var data = MobGunData.from(npc);
        var state = new Object() {
            int phase, boarded, left, last, shots;
            com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity car;
        };
        return new Runnable() {
            private void cleanup() {
                npc.discard();
                if (state.car != null) state.car.discard();
                AirRaidGameTests.remove(pilot);
                field.close();
            }

            @Override public void run() {
                try {
                    step();
                } catch (Throwable failure) {
                    cleanup();
                    throw failure;
                }
            }

            private void step() {
                int now = npc.tickCount;
                if (state.phase == 0 && npc.weapons.rifle()) {
                    var gun = data.gunData();
                    if (state.left == 0) state.left = gun.ammo.get();
                    if (gun.ammo.get() < state.left) {
                        if (state.shots++ > 0) test.assertTrue(now - state.last == 3, "SKS cadence " + (now-state.last));
                        state.last = now;
                        state.left = gun.ammo.get();
                    }
                    if (state.shots == 3) {
                        if (air) {
                            // The native physics body keeps falling even if only the entity
                            // position is moved. Start a powered hover for the entire lock.
                            var helicopter = test.spawn(ModEntities.AH1F.get(), start.offset(24, 55, 7));
                            helicopter.setEnergy(helicopter.getMaxEnergy());
                            helicopter.setEngineStart(true);
                            helicopter.setEngineStartOver(true);
                            helicopter.setHoverMode(true);
                            helicopter.setPower(.12f);
                            helicopter.setSynchedPropellerRot(.12f);
                            state.car = helicopter;
                        } else {
                            state.car = test.spawn(ModEntities.BA10.get(), start.offset(24, 1, 7));
                            state.car.setEnergy(state.car.getMaxEnergy());
                        }
                        pilot.setGameMode(GameType.SURVIVAL);
                        test.assertTrue(state.car.boardSeat(pilot, 0), "Driver seat");
                        state.boarded = now;
                        state.phase = 1;
                    }
                }
                if (state.phase == 1) {
                    // A second enemy boarded between scans. Count every SKS round
                    // spent on the walker until the specialist actually changes guns.
                    if (npc.weapons.rifle()) {
                        int left = data.gunData().ammo.get();
                        if (left < state.left) {
                            test.assertTrue(npc.getTarget() == foot && now - state.last == 3
                                    && left == state.left - 1, "SKS shot at " + now + " previous=" + state.last
                                    + " rounds=" + left + "/" + state.left + " target=" + npc.getTarget());
                            state.shots++;
                            state.last = now;
                            state.left = left;
                        }
                    }
                    if (air) test.assertTrue(!state.car.onGround() && !state.car.isWreck()
                            && pilot.getVehicle() == state.car, "Aircraft stopped flying during lock");
                    if (npc.getTarget() == pilot && !npc.weapons.rifle()) {
                        test.assertTrue(npc.getMainHandItem().is(air ? ModItems.IGLA_9K38.get() : ModItems.RPG.get()), "Wrong primary");
                        if (data.gunData().ammo.get() < 1) {
                            state.phase = 2;
                            pilot.stopRiding();
                            foot.setGameMode(GameType.CREATIVE);
                            pilot.setPos(Vec3.atBottomCenterOf(field.origin.east(14)));
                            state.car.discard();
                        }
                    }
                }
                boolean done = state.phase == 2 && npc.getTarget() == pilot && npc.weapons.rifle();
                if (!done && now < 290) return;
                int ammo = data.gunData().ammo.get();
                String result = "NBT mixed air=" + air + " phase=" + state.phase + " shots=" + state.shots
                        + " held=" + npc.getMainHandItem() + " clip=" + ammo + "/" + state.left + " t=" + now;
                System.out.println(result);
                test.assertTrue(done && ammo == state.left && now - state.boarded < 125, result);
                cleanup();
                test.succeed();
            }
        };
    }

    @GameTest(template = "dr_sbw_floor", batch = "npc_tuning_roles")
    public static void allRoles(GameTestHelper test) {
        for (var role : TerroristEntity.Role.values()) {
            String type = "dragonrise_reforge:" + role.id;
            String selector = "@e[type=" + type + ",tag=dr_demo,sort=nearest,limit=1]";
            test.assertTrue(run(test, "summon " + type
                    + " ~ ~ ~ {Tags:[\"dr_demo\"],DrSpreadMultiplier:0.5f,DrDamageMultiplier:2.0f,DrAvoidAircraft:0b}") == 1, type);
            test.assertTrue(run(test, "data get entity " + selector + " DrSpreadMultiplier 100") == 50
                    && run(test, "data get entity " + selector + " DrDamageMultiplier 100") == 200, "Cannot inspect " + type);
            var npc = test.getLevel().getEntitiesOfClass(TerroristEntity.class,
                    new net.minecraft.world.phys.AABB(test.absolutePos(AT)).inflate(2), m -> m.getTags().contains("dr_demo")).get(0);
            test.assertTrue(!npc.avoidsAircraft() && npc.role == role, "Role mismatch " + type);
            npc.discard();
        }
        System.out.println("NBT roles=" + TerroristEntity.Role.values().length);
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "npc_tuning_drop")
    public static void singleDrop(GameTestHelper test) {
        var player = AirRaidGameTests.player(test);
        var npc = test.spawn(ModEntities.TERRORIST_ANTI_TANK.get(), AT);
        npc.weapons.select(true);
        npc.weapons.select(false);
        npc.weapons.select(true);
        npc.setDropChance(EquipmentSlot.MAINHAND, 2);
        var area = npc.getBoundingBox().inflate(4);
        npc.hurt(player.damageSources().playerAttack(player), 1000);
        var guns = test.getLevel().getEntitiesOfClass(ItemEntity.class, area, i -> i.getItem().getItem() instanceof GunItem);
        System.out.println("NBT drop guns=" + guns.size() + " dead=" + !npc.isAlive());
        test.assertTrue(!npc.isAlive() && guns.size() <= 1 && guns.stream().noneMatch(i -> i.getItem().is(ModItems.RPG.get())),
                "Duplicate equipment or hidden launcher drop");
        guns.forEach(ItemEntity::discard);
        npc.discard();
        AirRaidGameTests.remove(player);
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "npc_tuning_rpm", timeoutTicks = 400)
    public static void fractionalRpm(GameTestHelper test) {
        var field = new AirRaidGameTests.TestField(test, AT);
        field.fill(-3, -1, -2, 18, -1, 2, Blocks.STONE);
        field.player.setPos(Vec3.atBottomCenterOf(field.origin.east(11)));
        AirRaidGameTests.onLoadedRange(test, field.origin, field.origin.east(12), field::close, () -> {
            var npc = test.spawn(ModEntities.TERRORIST.get(), AT);
            npc.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            var gun = InfantryFireGameTests.rifle(npc).gunData();
            gun.propertyOverrideString.set("{\"Damage\":4,\"RPM\":500}");
            gun.invalidateProperties();
            var shots = new java.util.ArrayList<Integer>();
            return new Runnable() {
                int left = gun.ammo.get();
                public void run() {
                    if (gun.ammo.get() < left) shots.add(npc.tickCount);
                    left = gun.ammo.get();
                    if (shots.size() < 11 && npc.tickCount < 100) return;
                    System.out.println("NBT 500 RPM shots=" + shots);
                    npc.discard();
                    field.close();
                    test.assertTrue(shots.size() == 11, "No sustained fire");
                    for (int i = 0; i < shots.size(); i++)
                        test.assertTrue(shots.get(i) - shots.get(0) == (12*i + 4) / 5, "Accumulated timing error " + shots);
                    test.succeed();
                }
            };
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "npc_tuning_switch")
    public static void switchAndReload(GameTestHelper test) {
        for (var type : List.of(ModEntities.TERRORIST_ANTI_TANK, ModEntities.TERRORIST_ANTI_AIR)) {
            var npc = test.spawn(type.get(), AT);
            var state = MobGunState.INSTANCE;
            var data = MobGunData.from(npc);
            var primary = data.getSelection().key;
            var launcher = data.gunData();
            launcher.ammo.set(0);
            launcher.save();
            state.setAmmo(npc, 2);
            npc.weapons.readyAt = npc.tickCount + 7;
            npc.weapons.select(true);
            var rifle = data.gunData();
            test.assertTrue(npc.weapons.rifle() && rifle.ammo.get() > 0 && data.getSelection().key.equals("sks"), "No SKS");
            rifle.ammo.set(5);
            rifle.save();
            state.setAmmo(npc, 13);
            npc.weapons.readyAt = npc.tickCount + 3;
            merge(test, npc, "DrSpreadMultiplier:0.25f,DrDamageMultiplier:2f");
            npc = reload(test, npc);
            data = MobGunData.from(npc);
            for (int i = 0; i < 5; i++) {
                npc.weapons.select(false);
                test.assertTrue(data.getSelection().key.equals(primary) && data.gunData().ammo.get() == 0
                        && state.ammo(npc) == 2 && npc.weapons.readyAt - npc.tickCount == 7, "Refilled launcher");
                npc.weapons.select(true);
                test.assertTrue(npc.weapons.rifle() && data.gunData().ammo.get() == 5
                        && state.ammo(npc) == 13 && npc.weapons.readyAt - npc.tickCount == 3, "Refilled SKS");
            }
            var live = npc;
            long goals = live.goalSelector.getAvailableGoals().stream().filter(wrapper ->
                    wrapper.getGoal() instanceof com.atsuishio.superbwarfare.entity.ai.goal.GunShootGoal<?>).count();
            test.assertTrue(goals == 1 && npc.getOffhandItem().isEmpty(), "Duplicate goal or equipment");
            System.out.println("NBT switch " + primary + " saved SKS=5+13 launcher=0+2 cooldowns=3/7");
            npc.discard();
        }
        test.succeed();
    }
}
