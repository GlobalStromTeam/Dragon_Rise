package com.redabysslucia.dragonrise_reforge.client.toolgun;

import cn.solarmoon.spark_core.physics.PhysicsHost;
import cn.solarmoon.spark_core.physics.level.PhysicsLevel;
import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsRegistry;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.*;
import com.jme3.bullet.CollisionSpace;
import com.jme3.bullet.PhysicsSpace;
import com.jme3.bullet.collision.PhysicsCollisionObject;
import com.jme3.bullet.collision.shapes.BoxCollisionShape;
import com.jme3.bullet.joints.New6Dof;
import com.jme3.bullet.joints.PhysicsJoint;
import com.jme3.bullet.joints.motors.MotorParam;
import com.jme3.bullet.objects.PhysicsRigidBody;
import com.jme3.math.Vector3f;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.powertrain.GroundDrive;
import com.redabysslucia.dragonrise_reforge.toolgun.Tuning;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3d;

import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.*;

/** Detached firing range. Only immutable geometry and transforms cross the render/solver boundary.
 * SBW's server VehicleBody owns chunk tickets, damage callbacks and sounds, so it must never be
 * attached here. We use its model-specific plans, body builders and suspension joints directly. */
final class RangePhysics {
    static final int HZ=120;
    private static final ExecutorService SOLVER=Executors.newSingleThreadExecutor(r->{
        var t=new Thread(r,"DragonRise firing range");
        t.setDaemon(true);
        return t;
    });

    record Frame(Vec3 origin, Quaternionf attitude, double slide, Map<String,Float> wheels) {}
    private record Mount(String id,String parent,NativeTurretMountPlan plan) {}
    private record Plan(NativeHullPlan hull, RigidBodyTuning tuning, List<NativeAssemblyModule> modules,
                        List<String> wheels, double gravity, NativeTurretMountPlan primary) {}
    private record Request(Map<String,Double> settings, String ammo, int count, double interval,
                           double impulse, Vec3 point, Vec3 direction, float yaw, int radius) {}
    private record Result(Frame[] frames,int bodies,int joints, int contacts) {}
    private Request requested;
    private CompletableFuture<Result> job;
    private Result result;
    private VehicleEntity detached;
    private boolean failed;
    private boolean superseded;
    private int radius=20;

    int radius() { return radius; }
    boolean failed() { return failed; }
    String label() {
        if (failed) return "当前模型无法装配 · 简化预览";
        if (result==null || superseded) return "正在计算接地…";
        return "地面物理   "+result.bodies+" 刚体   "+result.joints+" 关节";
    }
    void close() {
        if (job!=null) job.cancel(false);
        result=null; job=null; detached=null; requested=null;
    }

    // Plan from an unspawned copy so neither the entity data cache nor the player's drive channel is touched.
    void prepare(VehicleEntity target,String name,String ammo,Map<String,Double> draft,int count,double interval,double impulse) {
        radius=Math.max(20,Math.min(64,(int)Math.ceil(Math.max(target.getBoundingBox().getXsize(),target.getBoundingBox().getZsize())*2)));
        Map<String,Double> settings=new HashMap<>();
        for (var entry:draft.entrySet()) {
            String k=entry.getKey();
            if (k.startsWith("p.") || k.startsWith("e.") || k.equals("mass")) settings.put(k,entry.getValue());
        }
        superseded=false;
        if (requested!=null && requested.ammo.equals(ammo) && requested.count==count &&
                requested.interval==interval && requested.impulse==impulse && requested.settings.equals(settings)) return;
        if (job!=null && !job.isDone()) { superseded=true;return; } // Coalesce rapid edits. A stale solve is never displayed for the new draft.
        result=null; failed=false;
        Vec3 point=target.getShootPos(name,1).subtract(target.position());
        Vec3 dir=target.getShootVec(name,1).normalize();
        requested=new Request(Map.copyOf(settings),ammo,count,interval,impulse,point,dir,target.getYRot(),radius);
        try {
            if (detached==null) detached=(VehicleEntity)Objects.requireNonNull(target.getType().create(target.level()));
            ((Tuning.Holder)detached).dr$setTuning(new Tuning(settings));
            Plan plan;
            try { plan=plan(detached); }
            finally { GroundDrive.unbind(detached); }
            Request input=requested;
            job=CompletableFuture.supplyAsync(()->solve(plan,input,null),SOLVER);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError problem) {
            failure(problem);
        }
    }

    private void failure(Throwable t) {
        failed=true;
        Dragonrise_reforge.LOGGER.warn("[ToolGun] isolated range unavailable",t);
    }
    Frame frame(double seconds) {
        if (superseded || failed || job==null || !job.isDone()) return null;
        if (result==null) {
            try { result=job.join(); }
            catch (CompletionException | CancellationException e) { failure(e);return null; }
            Dragonrise_reforge.LOGGER.debug("[ToolGun] range bodies={} joints={} manifolds={} rest={} end={}",
                    result.bodies,result.joints,result.contacts,result.frames[0].origin,
                    result.frames[result.frames.length-1].origin);
        }
        return result.frames[Math.min(result.frames.length-1,(int)Math.round(seconds*HZ))];
    }

    // These Kotlin plan factories and their result wrappers are private in SBW 32456d7c.
    // Keep the version boundary here; no reflective writes to the entity or the live physics session.
    private static Object invoke(Object owner,String name,Class<?>[] types,Object... args) throws ReflectiveOperationException {
        Method method=owner.getClass().getDeclaredMethod(name,types);
        method.setAccessible(true);
        return method.invoke(owner,args);
    }
    private static Object part(Object owner,String name) throws ReflectiveOperationException {
        return invoke(owner,name,new Class<?>[0]);
    }
    private static Object assemble(String method,VehicleEntity v,Object profile) throws ReflectiveOperationException {
        return Objects.requireNonNull(invoke(VehiclePhysics.INSTANCE,method,
                new Class<?>[]{VehicleEntity.class,profile.getClass()},v,profile),method);
    }
    private static Plan plan(VehicleEntity v) throws ReflectiveOperationException {
        var data=v.computed();
        var physics=data.getPhysics();
        String id=EntityType.getKey(v.getType()).toString();
        var model=VehiclePhysicsRegistry.INSTANCE.runtimeModel$superbwarfare(v,data);
        float mass=data.getMass();
        var track=TrackedPhysicsPolicy.INSTANCE.profileFor(id,mass,model,physics);
        var wheel=WheeledPhysicsPolicy.INSTANCE.profileFor(id,mass,model,physics);
        var fixed=StaticTurretPhysicsPolicy.INSTANCE.profileFor(id,mass,model,physics);
        var ship=ShipPhysicsPolicy.INSTANCE.profileFor(id,mass,model,physics);
        var air=AirPhysicsPolicy.INSTANCE.profileFor(id,mass,model,physics);
        NativeHullPlan hull;
        RigidBodyTuning tuning;
        var modules=new ArrayList<NativeAssemblyModule>();
        var names=new ArrayList<String>();
        var mounts=new ArrayList<Mount>();
        Object assembly=null;
        ChassisJointModule chassis=null;
        if (track!=null) {
            assembly=assemble("planTrackedAssembly",v,track);
            var drive=(NativeTrackedPlan)part(assembly,"getTracked");
            hull=drive.getHull();
            tuning=VehicleBody.Companion.wheeledHullTuning(drive.getHullFriction());
            modules.add(new TrackedDriveModule(drive,track.getStepHeightM(),track.getMassKg()));
            for (var w:drive.getAllWheels()) names.add(w.getBone());
        } else if (wheel!=null) {
            assembly=assemble("planWheeledAssembly",v,wheel);
            var drive=(NativeWheeledPlan)part(assembly,"getWheeled");
            hull=drive.getHull();
            tuning=VehicleBody.Companion.wheeledHullTuning(drive.getHullFriction());
            if (!drive.getSections().isEmpty()) {
                chassis=new ChassisJointModule(drive.getSections(),tuning,Map.of());
                modules.add(chassis);
            }
            modules.add(new WheeledDriveModule(drive,wheel.getStepHeightM(),wheel.getMassKg(),chassis));
            for (var w:drive.getWheels()) names.add(w.getName());
        } else if (fixed!=null) {
            var turret=(NativeTurretMountPlan)assemble("planMount",v,fixed);
            hull=turret.getHull();
            tuning=VehicleBody.Companion.turretBodyTuning(fixed.getFriction());
            mounts.add(new Mount("main",null,turret));
        } else if (ship!=null) {
            assembly=assemble("planShipAssembly",v,ship);
            var boat=(NativeShipPlan)part(assembly,"getShip");
            hull=boat.getHull();
            tuning=VehicleBody.Companion.wheeledHullTuning(boat.getLandFriction());
        } else if (air!=null) {
            var plane=(NativeAirPlan)assemble("planAirAssembly",v,air);
            hull=plane.getHull();
            tuning=VehicleBody.Companion.airHullTuning(plane.getFriction());
            if (!plane.getGearWheels().isEmpty()) modules.add(new LandingGearModule(plane));
        } else throw new IllegalArgumentException("No native model for "+id);
        if (assembly!=null) for (var mount:(List<?>)part(assembly,"getTurretMounts"))
            mounts.add(new Mount((String)part(mount,"getTurretId"),(String)part(mount,"getParentTurretId"),
                    (NativeTurretMountPlan)part(mount,"getMountPlan")));
        Map<String,TurretMountModule> parents=new HashMap<>();
        for (var mount:mounts) {
            var turret=new TurretMountModule(mount.plan,tuning,mount.id,parents.get(mount.parent));
            if (chassis!=null) {
                turret.setChassis(chassis);
                var info=v.turretRuntime(mount.id);
                if (info!=null) turret.setChassisId(ChassisJointModuleKt.chassisOwner(v,info.getDef().getYawBone()));
            }
            parents.put(mount.id,turret);
            modules.add(turret);
        }
        return new Plan(hull,physics.hullTuning$superbwarfare(tuning),modules,names,physics.getGravity(),
                mounts.isEmpty()?null:mounts.get(0).plan);
    }

    private static final class Host implements PhysicsHost {
        private final Map<String,PhysicsCollisionObject> bodies=new HashMap<>();
        @Override public PhysicsLevel getPhysicsLevel() { throw new IllegalStateException("No live world in preview"); }
        @Override public Map<String,PhysicsCollisionObject> getAllPhysicsBodies() { return bodies; }
    }
    private static Vector3f location(PhysicsRigidBody b) { return b.getPhysicsLocation(new Vector3f()); }
    private static Quaternionf rotation(PhysicsRigidBody b) {
        var q=b.getPhysicsRotation(new com.jme3.math.Quaternion());
        return new Quaternionf(q.getX(),q.getY(),q.getZ(),q.getW()).normalize();
    }
    private static Vector3f rotated(Quaternionf q,Vector3f point) {
        var v=q.transform(new org.joml.Vector3f(point.x,point.y,point.z));
        return new Vector3f(v.x,v.y,v.z);
    }
    private static Vector3f vector(Vec3 v) { return new Vector3f((float)v.x,(float)v.y,(float)v.z); }
    private static Vector3f vector(Vector3d v) { return new Vector3f((float)v.x,(float)v.y,(float)v.z); }

    // Driving and firing share SBW geometry, joint construction and native space teardown.
    // No registration in the world's VehiclePhysics session map.
    void drive(VehicleEntity target,DriveRun run) {
        try {
            if (detached==null) detached=(VehicleEntity)Objects.requireNonNull(target.getType().create(target.level()));
            ((Tuning.Holder)detached).dr$setTuning(new Tuning(run.settings));
            Plan plan;
            try { plan=plan(detached); }
            finally { GroundDrive.unbind(detached); }
            SOLVER.execute(()->{
                if (run.cancelled) return;
                try { solve(plan,null,run); }
                catch (RuntimeException | LinkageError error) { run.failure(error); }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            run.failure(error);
        }
    }

    private static Result solve(Plan plan,Request input,DriveRun drive) {
        var space=new PhysicsSpace(PhysicsSpace.BroadphaseType.DBVT);
        var joints=new ArrayList<PhysicsJoint>();
        try {
            space.setAccuracy(1f/HZ);
            space.getSolverInfo().setNumIterations(30);
            space.setGravity(new Vector3f(0,-(float)plan.gravity,0));
            // Merge all contiguous full cubes into a single slab: no internal tile seams to catch a tyre.
            var floor=drive!=null?drive.road():new PhysicsRigidBody(new BoxCollisionShape(input.radius,.5f,input.radius),0);
            if (drive==null) floor.setPhysicsLocation(new Vector3f(0,-.5f,0));
            floor.setFriction(.9f);
            floor.setCollisionGroup(1); floor.setCollideWithGroups(2);
            space.addCollisionObject(floor);
            var host=new Host();
            var yaw=new Quaternionf().rotationY(drive!=null?0:(float)Math.toRadians(-input.yaw));
            var at=new Vec3(0,.15,0);
            var hull=NativeBodyBuilder.INSTANCE.buildCompoundBoxBody("preview_hull",plan.hull,host,
                    plan.tuning,at,yaw,plan.hull.getMassCenter(),null);
            var bodies=new ArrayList<PhysicsRigidBody>();
            bodies.add(hull);
            List<PhysicsRigidBody> wheels=List.of();
            var recoilBody=hull;
            PhysicsRigidBody trunnion=null;
            for (var module:plan.modules) {
                var parts=module.constructOnServerThread("preview",host,hull,plan.hull,at,yaw);
                if (module instanceof GroundDriveModule ground) {
                    wheels=parts.getBodies();
                    if (drive!=null) drive.connect(ground,parts);
                }
                if (module instanceof TurretMountModule && recoilBody==hull) {
                    recoilBody=parts.getBodies().get(parts.getBodies().size()-1);
                    if (parts.getBodies().size()==3) trunnion=parts.getBodies().get(1);
                }
                for (var joint:parts.getJoints()) if (joint instanceof New6Dof dof) {
                    // Stationary firing test: hold aim, apply parking brake, retain vertical travel and damping.
                    if (module instanceof TurretMountModule) {
                        var angles=dof.getAngles(new Vector3f());
                        for (int i=0;i<3;i++) lock(dof,i+3,angles.get(i));
                    } else if (module instanceof GroundDriveModule && drive==null) lock(dof,3,0);
                }
                bodies.addAll(parts.getBodies());
                joints.addAll(parts.getJoints());
            }
            float minY=Float.POSITIVE_INFINITY;
            for (var body:bodies) {
                var box=body.boundingBox(null);
                minY=Math.min(minY,box.getCenter(new Vector3f()).y-box.getYExtent());
            }
            if (!Float.isFinite(minY)) throw new IllegalStateException("Nonfinite bounds");
            for (var body:bodies) {
                var pos=location(body);pos.y+=.03f-minY;body.setPhysicsLocation(pos);
                body.setCollisionGroup(2);body.setCollideWithGroups(1);
                space.addCollisionObject(body);
            }
            for (var joint:joints) space.addJoint(joint);
            if (drive!=null) {
                drive.advance(space,hull,plan.hull);
                return null;
            }
            var center=vector(plan.hull.getMassCenter());
            var inverseYaw=new Quaternionf(yaw).conjugate();
            var neutral=trunnion==null?null:rotated(new Quaternionf(rotation(trunnion)).conjugate(),
                    location(recoilBody).subtract(location(trunnion)));
            var frames=new Frame[(int)Math.ceil((1.6+input.interval*(input.count-1))*HZ)+1];
            float[] resting=new float[wheels.size()];
            int fired=0,contacts=0;
            for (int step=-HZ;step<frames.length;step++) {
                if (step>=0 && fired<input.count && step>=Math.round(fired*input.interval*HZ)) {
                    Quaternionf delta=rotation(hull).mul(inverseYaw);
                    var offset=rotated(delta,vector(input.point)).addLocal(location(hull))
                            .subtractLocal(rotated(rotation(hull),center)).subtractLocal(location(recoilBody));
                    if (input.impulse>0) {
                        for (var b:bodies) b.activate(true);
                        recoilBody.applyImpulse(rotated(delta,vector(input.direction)).multLocal((float)-input.impulse),offset);
                    }
                    fired++;
                }
                float stroke=0;
                if (trunnion!=null) {
                    var rot=rotation(trunnion);
                    var forward=rotated(rot,Vector3f.UNIT_Z);
                    stroke=rotated(rot,neutral).subtract(location(recoilBody).subtract(location(trunnion))).dot(forward);
                    float speed=trunnion.getLinearVelocity(new Vector3f()).subtractLocal(recoilBody.getLinearVelocity(new Vector3f())).dot(forward);
                    float force=plan.primary.getRecoilStiffnessNPerM()*stroke+plan.primary.getRecoilDampingNsPerM()*speed;
                    if (Float.isFinite(force)) {
                        recoilBody.applyCentralForce(forward.mult(force));
                        trunnion.applyCentralForce(forward.mult(-force));
                    }
                }
                if (step>=0) {
                    var rot=rotation(hull);
                    var pos=location(hull);
                    var root=pos.subtract(rotated(rot,center));
                    if (!rot.isFinite() || !Vector3f.isValidVector(root) || root.length()>input.radius*2)
                        throw new IllegalStateException("Unstable firing range");
                    var wheelMoves=new HashMap<String,Float>();
                    var inverse=new Quaternionf(rot).conjugate();
                    for (int i=0;i<Math.min(wheels.size(),plan.wheels.size());i++) {
                        float y=rotated(inverse,location(wheels.get(i)).subtract(pos)).y;
                        if (step==0) resting[i]=y;
                        wheelMoves.put(plan.wheels.get(i),y-resting[i]);
                    }
                    frames[step]=new Frame(new Vec3(root.x,root.y,root.z),rot.mul(inverseYaw),Math.max(0,stroke),wheelMoves);
                    if (step==0) contacts=space.countManifolds();
                }
                space.update(1f/HZ);
            }
            if (contacts==0) throw new IllegalStateException("No ground contacts");
            return new Result(frames,bodies.size(),joints.size(),contacts);
        } finally {
            for (var joint:joints) if (joint.getPhysicsSpace()==space) space.removeJoint(joint);
            space.destroy();
            CollisionSpace.setLocalThreadPhysicsSpace(null);
        }
    }

    private static void lock(New6Dof dof,int axis,float angle) {
        dof.set(MotorParam.LowerLimit,axis,angle);
        dof.set(MotorParam.UpperLimit,axis,angle);
    }
}
