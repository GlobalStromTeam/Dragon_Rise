package com.redabysslucia.dragonrise_reforge.client.toolgun;

import com.atsuishio.superbwarfare.physics.*;
import com.atsuishio.superbwarfare.physics.ground.*;
import com.jme3.bullet.PhysicsSpace;
import com.jme3.bullet.collision.AfMode;
import com.jme3.bullet.collision.ManifoldPoints;
import com.jme3.bullet.collision.PersistentManifolds;
import com.jme3.bullet.collision.shapes.MeshCollisionShape;
import com.jme3.bullet.collision.shapes.infos.IndexedMesh;
import com.jme3.bullet.joints.New6Dof;
import com.jme3.bullet.joints.motors.MotorParam;
import com.jme3.bullet.objects.PhysicsRigidBody;
import com.jme3.math.Vector3f;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.powertrain.SprintTelemetry;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.*;

import static com.redabysslucia.dragonrise_reforge.client.toolgun.DriveCourse.*;
import static com.redabysslucia.dragonrise_reforge.client.toolgun.RangePhysics.HZ;

/** A single deterministic run on the range thread. Frames become visible progressively via published. */
final class DriveRun {
    static final int SECONDS=16, FPS=60;
    static final double DT=1d/HZ;
    record Frame(Vec3 root, Quaternionf rotation, VehiclePhysicsRenderState gear, double kmh, double pitch,
                 double roll, int contacts, double compression, double brakingDistance, double distance, SprintTelemetry.Gauge gauge) {}
    private record Axle(New6Dof joint,double radius,boolean driven,boolean steering,double x,double z,double weight) {}
    final DriveCourse course;
    final int strength,speed;
    final Map<String,Double> settings;
    private final Frame[] frames;
    private final SprintTelemetry sprint;
    private final double[] splits=new double[4];
    private volatile int crossed;
    private final int seconds;
    double split(int index) { return index<crossed?splits[index]:Double.NaN; }
    double limit() {
        if (crossed==4) return splits[3];
        return finish.isEmpty()?seconds:Math.max(.01,published/(double)FPS);
    }
    private final List<Axle> axles=new ArrayList<>();
    private final Map<Long,Integer> indices=new HashMap<>();
    private final GroundWaterState dry=new GroundWaterState();
    private final int end;
    private GroundDriveModule ground;
    private List<PhysicsRigidBody> tyres;
    private double halfWidth=.5, halfLength=.5;
    private GroundDriveConfig config;
    private GroundDriveController driver;
    private TrackGrip left,right;
    private double maxAngle,weight,drivenWeight;
    private boolean[] contact;
    private int contactCount;
    volatile boolean cancelled;
    volatile int published=-1;
    volatile double maximumSpeed;
    volatile String finish="";

    DriveRun(DriveCourse course,int strength,int speed,Map<String,Double> settings,SprintTelemetry sprint) {
        this.sprint=sprint;
        seconds=sprint==null?SECONDS:SprintTelemetry.LIMIT_SECONDS;
        frames=new Frame[seconds*FPS+1];
        this.course=course;
        this.speed=speed;
        this.strength=strength;
        this.settings=Map.copyOf(settings);
        end=sprint!=null?145:(int)Math.ceil(speed/3.6*SECONDS)+60;
    }

    Frame read(double time) {
        int available=published;
        if (available<0) return null;
        if (crossed==4 && time>=splits[3]) return frames[available];
        return frames[Math.min(available,Math.max(0,(int)Math.round(time*FPS)))];
    }
    void failure(Throwable e) {
        if (cancelled) return;
        finish="当前车型无法演算";
        Dragonrise_reforge.LOGGER.warn("[ToolGun] drive preview unavailable",e);
    }

    PhysicsRigidBody road() {
        int rows=(int)((end-START)/STEP);
        // Split the twisted course down its centre. All other profiles are uniform across the road.
        int[] lanes=course==TWIST?new int[]{-HALF_WIDTH,-1,0,1,HALF_WIDTH}:new int[]{-HALF_WIDTH,HALF_WIDTH};
        int n=lanes.length;
        Vector3f[] vertices=new Vector3f[(rows+1)*n];
        int[] triangles=new int[rows*(n-1)*6];
        int next=0;
        for (int j=0;j<=rows;j++) for (int i=0;i<n;i++) {
            int a=j*n+i;
            float z=(float)(START+j*STEP);
            vertices[a]=new Vector3f(lanes[i],(float)course.height(lanes[i],z,strength),z);
            if (i==n-1 || j==rows) continue;
            triangles[next++]=a; triangles[next++]=a+n; triangles[next++]=a+n+1;
            triangles[next++]=a; triangles[next++]=a+n+1; triangles[next++]=a+1;
        }
        var shape=new MeshCollisionShape(true,new IndexedMesh(vertices,triangles));
        shape.setMargin(.005f);
        return new PhysicsRigidBody(shape,0);
    }

    void connect(GroundDriveModule module,ModuleParts parts) {
        ground=module;
        tyres=parts.getBodies();
        if (module instanceof TrackedDriveModule tracks) {
            config=tracks.getPlan().getDriveConfig();
            var rollers=tracks.getPlan().getAllWheels();
            double sideLoad=config.getMassKg()*config.getGravity()*.5;
            int perSide=(int)rollers.stream().filter(NativeTrackedWheelPlan::isSprung).count()/2;
            left=new TrackGrip(sideLoad,perSide);
            right=new TrackGrip(sideLoad,perSide);
            for (var w:rollers) add(parts,w.getContactRadiusM(),true,false,w.getHubLocal(),sideLoad*2/rollers.size());
        } else if (module instanceof WheeledDriveModule wheels) {
            config=wheels.getPlan().getDriveConfig();
            maxAngle=wheels.getPlan().getMaxSteerRad();
            for (var w:wheels.getPlan().getWheels()) {
                add(parts,w.getRadiusM(),w.getDriven(),w.getSteerable(),w.getHubLocal(),w.getStaticLoadN());
            }
        }
        if (config==null || axles.isEmpty() || drivenWeight<=0) throw new IllegalStateException("No drive axle");
        driver=new GroundDriveController(config);
        contact=new boolean[axles.size()];
        // Spark usually sets the sampling interval in its pre-step subscription. This isolated module
        // has no PhysicsLevel; supply the interval before calling SBW's wheel/belt pose sampler.
        try {
            var dt=module.getClass().getDeclaredField("stepDt");
            dt.setAccessible(true);
            dt.setDouble(module,DT);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
    private void add(ModuleParts parts,double radius,boolean driven,boolean steering,org.joml.Vector3d hub,double load) {
        int i=axles.size();
        indices.put(parts.getBodies().get(i).nativeId(),i);
        double w=Math.max(1,load);
        axles.add(new Axle((New6Dof)parts.getJoints().get(i),radius,driven,steering,hub.x,hub.z,w));
        halfWidth=Math.max(halfWidth,Math.abs(hub.x));
        halfLength=Math.max(halfLength,Math.abs(hub.z));
        weight+=w;
        if (driven) drivenWeight+=w;
    }

    private double support(PhysicsSpace space) {
        Arrays.fill(contact,false);
        contactCount=0;
        double load=0;
        for (long m:space.listManifoldIds()) {
            Integer i=indices.get(PersistentManifolds.getBodyAId(m));
            if (i==null) i=indices.get(PersistentManifolds.getBodyBId(m));
            if (i==null || contact[i]) continue;
            for (int k=0;k<PersistentManifolds.countPoints(m);k++) {
                long point=PersistentManifolds.getPointId(m,k);
                if (ManifoldPoints.getDistance1(point)>.002 && ManifoldPoints.getAppliedImpulse(point)<=0) continue;
                contact[i]=true;
                contactCount++;
                load+=axles.get(i).weight;
                break;
            }
        }
        if (config.getTracked()) {
            // A continuous track shares normal load across the rollers still in contact.
            left.clear(); right.clear();
            for (int i=0;i<axles.size();i++) if (contact[i]) {
                grip(axles.get(i)).touch();
            }
            return (left.getContacts()>0?.5:0)+(right.getContacts()>0?.5:0);
        }
        return Math.min(1,load/weight);
    }

    private TrackGrip grip(Axle axle) { return axle.x>0?left:right; }

    private void control(PhysicsRigidBody hull,double support,double speedMps,org.joml.Vector3f forward,Vec3 root,boolean settling,boolean brake) {
        double top=config.getMaxForwardSpeedMps(),desired=sprint==null?Math.min(speed/3.6,top):top;
        double command=course.rack(root.z,strength);
        double yaw=Math.atan2(forward.x,forward.z);
        // Mild centre-line correction prevents numerically asymmetric contact from steering off a long course.
        double steeringFloor=settings.getOrDefault("floor",.25);
        double authority=steeringFloor+(1-steeringFloor)*clamp(Math.abs(speedMps)/(top*.2),0,1);
        double steer=settling?0:clamp(command-yaw*1.25-root.x*.14,-1,1)*authority;
        if (course!=SLALOM && Math.abs(steer)<.055) steer=0;
        double throttle=settling || brake?0:sprint!=null || speedMps<desired-1.5?1:desired/top;
        double ratedLoad=config.getMassKg()*config.getGravity();
        var output=driver.step(new GroundDriveInput(throttle,steer,brake||settling,true,speedMps,
                forward.y,support,DT,dry,support,ratedLoad*config.getTraction()*support,0,settling));
        double turn=output.getSteering()*(1-settings.getOrDefault("e.highSpeed",0d)*Math.min(1,Math.abs(speedMps)/20));
        double total=output.getDriveForceN()*(1-settings.getOrDefault("e.turnLoss",0d)*Math.abs(turn));
        double braking=brake||settling?config.getMassKg()*output.getBrakeDecelMps2()*output.getBrakeStrength()
                :output.getEngineBrakeForceN()*settings.getOrDefault("e.coast",1d);
        double differential=config.getTracked()?turn*output.getPivotSpeedMps():0;
        if (config.getTracked() && support>0 && !settling) {
            var q=hull.getPhysicsRotation(new com.jme3.math.Quaternion());
            var rot=new Quaternionf(q.getX(),q.getY(),q.getZ(),q.getW());
            var side=rot.transformPositiveX(new org.joml.Vector3f());
            var normal=rot.transformPositiveY(new org.joml.Vector3f());
            var axle=new Vector3f(side.x,side.y,side.z);
            var up=new Vector3f(normal.x,normal.y,normal.z);
            double lateral=hull.getLinearVelocity(new Vector3f()).dot(axle);
            double counter=GroundRolling.INSTANCE.lateralAcceleration(lateral,support,config.getGravity());
            hull.applyCentralForce(axle.mult((float)(config.getMassKg()*counter)));
            if (Math.abs(turn)>.01 && !brake) {
                double yawSpeed=hull.getAngularVelocity(new Vector3f()).dot(up)*halfWidth;
                double assist=GroundRolling.INSTANCE.trackTurnAcceleration(differential,yawSpeed,config.getGravity());
                double cap=ratedLoad*support*Math.min(.8,config.getTraction());
                hull.applyTorque(up.mult((float)(halfWidth*clamp(assist*config.getMassKg(),-cap,cap))));
            }
        }
        double demand=Math.min(desired,output.getTargetSpeedMps());
        double centerSpeed=config.getTracked() && course==SLALOM
                ?GroundRolling.INSTANCE.trackCenter(speedMps,demand,differential,DT,config.getAcceleration())
                :GroundRolling.INSTANCE.motorTarget(speedMps,demand,DT,config.getAcceleration());
        double onDrive=0;
        for (int i=0;i<axles.size();i++) if (contact[i] && axles.get(i).driven) onDrive+=axles.get(i).weight;
        for (int i=0;i<axles.size();i++) {
            var a=axles.get(i);
            if (a.steering) a.joint.getRotationMotor(1).set(MotorParam.ServoTarget,
                    (float)(-Math.copySign(1,a.z)*turn*maxAngle*output.getSteerAgilityScale()));
            double speedTarget=centerSpeed-Math.signum(a.x)*differential;
            float along=(float)(1+.85*output.getClimb());
            if (config.getTracked() && contact[i]) along*=grip(a).getLongitudinalScale();
            float across=config.getTracked()?GroundRolling.INSTANCE.trackLateralScale(a.z/halfLength,turn,speedMps):1.35f;
            tyres.get(i).setAnisotropicFriction(new Vector3f(across,along,along),AfMode.basic);
            double force=0;
            if (config.getTracked()) force=total*grip(a).loadAt(contact[i])/Math.max(1,support*ratedLoad);
            else if (a.driven && contact[i]) force=total*a.weight/Math.max(onDrive,drivenWeight*.35);
            if (braking>0 || settling) {
                speedTarget=0;
                force=braking*a.weight/weight;
            }
            var motor=a.joint.getRotationMotor(0);
            motor.set(MotorParam.TargetVelocity,(float)(-speedTarget/a.radius));
            motor.set(MotorParam.MaxMotorForce,(float)(Math.max(0,force)*a.radius));
        }
    }

    void advance(PhysicsSpace space,PhysicsRigidBody hull,NativeHullPlan plan) {
        if (ground==null) throw new IllegalStateException("No ground running gear");
        var m=plan.getMassCenter();
        var com=new org.joml.Vector3f((float)m.x,(float)m.y,(float)m.z);
        double brakeAt=-1, distance=0;
        Vec3 previous=null;
        int stopped=0;
        double startZ=0;
        for (int step=-HZ;step<=seconds*HZ;step++) {
            if (cancelled) return;
            var q=hull.getPhysicsRotation(new com.jme3.math.Quaternion());
            var orientation=new Quaternionf(q.getX(),q.getY(),q.getZ(),q.getW()).normalize();
            var center=hull.getPhysicsLocation(new Vector3f());
            var delta=orientation.transform(new org.joml.Vector3f(com));
            var root=new Vec3(center.x-delta.x,center.y-delta.y,center.z-delta.z);
            var forward=orientation.transformPositiveZ(new org.joml.Vector3f());
            var side=orientation.transformPositiveX(new org.joml.Vector3f());
            var up=orientation.transformPositiveY(new org.joml.Vector3f());
            var velocity=hull.getLinearVelocity(new Vector3f());
            double speedMps=forward.dot(velocity.x,velocity.y,velocity.z);
            if (!orientation.isFinite() || !Double.isFinite(root.lengthSqr()) || !Double.isFinite(speedMps)
                    || root.y < -3 || root.y>40) throw new IllegalStateException("Invalid drive sample");
            double support=support(space);
            if (step==0 && contactCount==0) throw new IllegalStateException("No tyre contact");
            boolean complete=false;
            if (step>=0) {
                if (sprint!=null) {
                    if (step==0) startZ=root.z;
                    double progress=root.z-startZ;
                    double t=SprintTelemetry.crossing(distance,progress,25*(crossed+1),step,HZ);
                    if (Double.isFinite(t)) {
                        splits[crossed]=t;
                        if (crossed==3) complete=true;
                        else crossed++;
                    }
                    distance=complete?100:progress;
                } else if (previous!=null) distance+=root.distanceTo(previous);
                previous=root;
                if (course==STOP && brakeAt<0 && root.z>=strength) brakeAt=distance;
            }
            control(hull,support,speedMps,forward,root,step<0,brakeAt>=0);
            if (step>=0) {
                ground.onPostPhysicsStep(hull,plan,step+1L,()->kotlin.Unit.INSTANCE);
                if (step%(HZ/FPS)==0 || complete) {
                    var gear=ground.getLatestRenderState();
                    double compression=0;
                    for (var wheel:gear.getWheels()) compression=Math.max(compression,wheel.getSuspensionTravel());
                    int index=complete?published+1:step/(HZ/FPS);
                    if (sprint!=null) root=new Vec3(root.x,root.y,distance);
                    frames[index]=new Frame(root,orientation,gear,speedMps*3.6,
                            Math.toDegrees(Math.asin(clamp(forward.y,-1,1))),Math.toDegrees(Math.atan2(side.y,up.y)),
                            contactCount,compression,brakeAt<0?-1:distance-brakeAt,distance,
                            sprint==null?null:sprint.sample(step*DT,speedMps*3.6));
                    maximumSpeed=Math.max(maximumSpeed,speedMps*3.6);
                    published=index;
                    if (complete) {crossed=4;finish="已冲线";break;}
                    if (Math.abs(root.x)>HALF_WIDTH-1 || root.z<START+5 || root.z>end-10) {finish="驶出跑道";break;}
                    if (up.y<.1) {finish="车体倾覆";break;}
                    stopped=brakeAt>=0 && velocity.length()<.1?stopped+1:0;
                    if (stopped>=FPS/2) {finish="已刹停";break;}
                }
            }
            space.update((float)DT);
        }
        if (finish.isEmpty()) finish=sprint==null?"已完成":"未跑完";
        var last=frames[published];
        Dragonrise_reforge.LOGGER.debug("[ToolGun] drive {} {} {} km/h samples={} distance={} end={} {}",
                course,strength,speed,published,last.distance,last.root,finish);
    }
    private static double clamp(double v,double min,double max) { return Math.max(min,Math.min(max,v)); }
}
