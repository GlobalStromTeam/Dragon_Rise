package com.redabysslucia.dragonrise_reforge.toolgun;

import com.redabysslucia.dragonrise_reforge.init.ModSounds;
import com.redabysslucia.dragonrise_reforge.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;

public final class SpawnTool {
    private SpawnTool() {}
    public record Place(ResourceLocation type,BlockPos support,long sequence,Map<String,String> edits) {}
    public record Inspect(ResourceLocation type) {}
    public record Template(ResourceLocation type,CompoundTag data) {}
    private static final Map<ServerPlayer,Long> INSPECTED=new com.google.common.collect.MapMaker().weakKeys().makeMap();
    public static void register() {
        ModNetwork.playToServer(Inspect.class,(m,b)->b.writeUtf(m.type.toString(),200),b->new Inspect(new ResourceLocation(b.readUtf(200))),(m,s)->{
            var ctx=s.get();var p=ctx.getSender();
            if(p!=null)ctx.enqueueWork(()->inspect(p,m.type));
            ctx.setPacketHandled(true);
        });
        ModNetwork.playToClient(Template.class,(m,b)->{b.writeUtf(m.type.toString(),200);b.writeNbt(m.data);},
                b->new Template(new ResourceLocation(b.readUtf(200)),b.readNbt()),(m,s)->{
                    var ctx=s.get();
                    ctx.enqueueWork(()->net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                            ()->()->com.redabysslucia.dragonrise_reforge.client.toolgun.ToolClient.template(m)));
                    ctx.setPacketHandled(true);
                });
        ModNetwork.playToServer(Place.class,(m,b)->{
            b.writeUtf(m.type.toString(),200);
            b.writeBlockPos(m.support); b.writeLong(m.sequence); b.writeVarInt(m.edits.size());
            m.edits.forEach((k,v)->{b.writeUtf(k,96);b.writeUtf(v,SpawnRules.MAX_TEXT);});
        },b->{
            var type=new ResourceLocation(b.readUtf(200));
            var pos=b.readBlockPos();
            long serial=b.readLong();
            int count=b.readVarInt();
            if(count<0 || count>SpawnRules.MAX_EDITS) throw new IllegalArgumentException("Invalid field count");
            var edits=new HashMap<String,String>();
            for(int i=0;i<count;i++)if(edits.put(b.readUtf(96),b.readUtf(SpawnRules.MAX_TEXT))!=null)
                throw new IllegalArgumentException("Duplicate field");
            return new Place(type,pos,serial,Map.copyOf(edits));
        },(m,s)->{
            var ctx=s.get(); var player=ctx.getSender();
            if(player!=null)ctx.enqueueWork(()->handle(player,m));
            ctx.setPacketHandled(true);
        });
    }

    // A client-created mob does not serialize server-only attributes. Only inspect fresh, untracked defaults.
    private static void inspect(ServerPlayer p,ResourceLocation id) {
        if(!ToolPackets.holding(p) || !p.isAlive() || p.isSpectator() || !(p.isCreative() || p.hasPermissions(2)))return;
        long now=p.serverLevel().getGameTime();
        if(INSPECTED.getOrDefault(p,-1L)>now || !ForgeRegistries.ENTITY_TYPES.containsKey(id))return;
        INSPECTED.put(p,now+2);
        var type=ForgeRegistries.ENTITY_TYPES.getValue(id);
        if(!SpawnRules.unavailable(type).isEmpty() || !type.isEnabled(p.level().enabledFeatures()))return;
        try {
            var e=type.create(p.serverLevel());
            if(e==null)return;
            var tag=SpawnRules.snapshot(e);
            if(tag.sizeInBytes()<=262144)
                ModNetwork.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(()->p),new Template(id,tag));
        }catch(RuntimeException | LinkageError ignored){ /* UI retains its local template. */ }
    }

    public static BlockHitResult ground(Player p) {
        var start=p.getEyePosition();
        var end=start.add(p.getLookAngle().scale(24));
        var level=p.level();
        var hit=level.clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        if(hit.getType()!=HitResult.Type.BLOCK || hit.getDirection()!=Direction.UP) return null;
        var point=hit.getLocation();
        for (var e:level.getEntities(p,new AABB(start,point).inflate(.35),e->e.isPickable()&&!e.isSpectator())) {
            if(e.getBoundingBox().inflate(e.getPickRadius()).clip(start,point).isPresent())return null;
        }
        return hit;
    }
    private static void tell(ServerPlayer p,String msg) {
        p.displayClientMessage(Component.literal("工具枪 · "+msg),true);
    }
    static void handle(ServerPlayer p, Place req) {
        if(!ToolPackets.holding(p) || p.isSpectator() || !p.isAlive())return;
        if(!p.isCreative() && !p.hasPermissions(2)){tell(p,"需要创造模式或管理员权限");return;}
        var l=p.serverLevel();
        var session=ToolStore.get(l).session(p);
        if(req.sequence<=session.lastService || req.sequence<1)return;
        session.lastService=req.sequence;
        long now=l.getGameTime();
        if(session.next>now){tell(p,"操作过快");return;}
        session.next=now+5;
        var hit=ground(p);
        if(hit==null || !hit.getBlockPos().equals(req.support) || p.getEyePosition().distanceToSqr(hit.getLocation())>576
                || !l.hasChunkAt(req.support) || !l.mayInteract(p,req.support) || !l.mayInteract(p,req.support.above())
                || ToolPackets.aim(p)!=null) {tell(p,"瞄准 24 格内无遮挡的地面");return;}
        if(!ForgeRegistries.ENTITY_TYPES.containsKey(req.type)){tell(p,"未注册的实体");return;}
        var type=ForgeRegistries.ENTITY_TYPES.getValue(req.type);
        String denied=SpawnRules.unavailable(type);
        if(!denied.isEmpty()){tell(p,denied);return;}
        if(!type.isEnabled(l.enabledFeatures())){tell(p,"存档未启用该实体");return;}
        try {
            var entity=type.create(l);
            if(entity==null || entity instanceof Player || entity instanceof ItemEntity item && item.getItem().isEmpty()){
                tell(p,"该类型缺少必要数据，不能独立生成");return;
            }
            if(l.getDifficulty()==net.minecraft.world.Difficulty.PEACEFUL && entity instanceof net.minecraft.world.entity.monster.Monster){
                tell(p,"和平难度无法保留敌对生物");return;
            }
            Vec3 point=hit.getLocation().add(0,.04,0);
            float yaw=p.getYRot()+180;
            entity.moveTo(point.x,point.y,point.z,yaw,0);
            UUID identity=entity.getUUID();
            SpawnRules.apply(entity,req.edits);
            if(!identity.equals(entity.getUUID()) || entity.isPassenger() || entity.isVehicle() || !entity.isAlive()){
                tell(p,"实体状态无效");return;
            }
            entity.moveTo(point.x,point.y,point.z,yaw,0);
            entity.setDeltaMovement(Vec3.ZERO);
            entity.setYHeadRot(yaw);
            var box=entity.getBoundingBox();
            if(entity instanceof com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity vehicle){
                vehicle.setBodyRotationDirect(new org.joml.Quaternionf().rotationY((float)Math.toRadians(-yaw)));
                vehicle.setOldPosAndRot();
                vehicle.updateOBB();
                // The registered entity size can be smaller than the rendered hull or barrel.
                for(var part:vehicle.getOBBs())for(var vertex:part.getVertices()){
                    if(!vertex.isFinite()){tell(p,"载具边界无效");return;}
                    Vec3 corner=new Vec3(vertex.x,Math.max(point.y,vertex.y),vertex.z);
                    box=box.minmax(new AABB(corner,corner));
                }
            }
            var border=l.getWorldBorder();
            if(!Double.isFinite(box.getSize()) || box.getSize()>64 || box.getXsize()>96 || box.getZsize()>96 || box.maxY>=l.getMaxBuildHeight()
                    || box.minY<l.getMinBuildHeight() || !border.isWithinBounds(box.minX,box.minZ)
                    || !border.isWithinBounds(box.maxX,box.maxZ)
                    || !l.hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                    || !l.noCollision(entity,box) || !l.getEntities(entity,box,e->e.isAlive()&&!e.isSpectator()).isEmpty()){
                tell(p,"落点空间不足，或区块未加载");return;
            }
            if(!l.addFreshEntity(entity)){tell(p,"服务端拒绝了生成");return;}
            ModNetwork.PACKET_HANDLER.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->p),
                    new ToolPackets.Beam(p.getId(),hit.getLocation()));
            l.playSound(null,p.getX(),p.getEyeY(),p.getZ(),ModSounds.TOOL_GUN_PASTE.get(),SoundSource.PLAYERS,.5f,1);
            tell(p,"已生成 "+type.getDescription().getString()+" #"+entity.getId());
        } catch(IllegalArgumentException ex) { tell(p,"字段或实体数据无效"); }
        catch(RuntimeException | LinkageError ex) { tell(p,"该实体无法在此处独立生成"); }
    }
}
