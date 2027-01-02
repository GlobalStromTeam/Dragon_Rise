package com.redabysslucia.dragonrise_reforge.toolgun;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.init.ModItems;
import com.redabysslucia.dragonrise_reforge.init.ModSounds;
import com.redabysslucia.dragonrise_reforge.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.*;
import net.minecraft.world.level.ClipContext;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import java.util.*;

@Mod.EventBusSubscriber(modid="dragonrise_reforge")
public final class ToolPackets {
    public enum Action { OPEN,COPY,PASTE,APPLY,TYPE,UNDO,REDO,KEEP,CLEAR,INSPECT,RESTORE,CREW,CLEAR_CREW,REPAIR,UPRIGHT,TOOLS }
    public static boolean service(Action action) {
        return action==Action.CREW || action==Action.CLEAR_CREW || action==Action.REPAIR || action==Action.UPRIGHT;
    }
    public record Request(Action action,int id,UUID uuid,long revision,Map<String,Double> values) {}
    public record State(int id,UUID uuid,long revision,Map<String,Double> values,boolean open,String status,float health,Map<String,Double> reserves,net.minecraft.nbt.CompoundTag info) {}
    public record Beam(int player,Vec3 end) {}
    private static final int LIMIT=256;
    public static void register() {
        ModNetwork.playToServer(Request.class,(m,b)->{
            b.writeEnum(m.action); b.writeVarInt(m.id); b.writeUUID(m.uuid); b.writeLong(m.revision); write(b,m.values);
        }, b->new Request(b.readEnum(Action.class),b.readVarInt(),b.readUUID(),b.readLong(),read(b)),(m,c)->{
            var ctx=c.get(); var player=ctx.getSender();
            if (player!=null) ctx.enqueueWork(()->handle(player,m));
            ctx.setPacketHandled(true);
        });
        ModNetwork.playToClient(State.class,(m,b)->{
            b.writeVarInt(m.id); b.writeUUID(m.uuid); b.writeLong(m.revision); write(b,m.values);
            b.writeBoolean(m.open); b.writeUtf(m.status,100); b.writeFloat(m.health); write(b,m.reserves); b.writeNbt(m.info);
        }, b->new State(b.readVarInt(),b.readUUID(),b.readLong(),read(b),b.readBoolean(),b.readUtf(100),b.readFloat(),read(b),b.readNbt()),(m,c)->{
            c.get().enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->com.redabysslucia.dragonrise_reforge.client.toolgun.ToolClient.receive(m)));
            c.get().setPacketHandled(true);
        });
        ModNetwork.playToClient(Beam.class,(m,b)->{
            b.writeVarInt(m.player); b.writeDouble(m.end.x); b.writeDouble(m.end.y); b.writeDouble(m.end.z);
        },b->new Beam(b.readVarInt(),new Vec3(b.readDouble(),b.readDouble(),b.readDouble())),(m,c)->{
            c.get().enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->com.redabysslucia.dragonrise_reforge.client.toolgun.ToolClient.beam(m)));
            c.get().setPacketHandled(true);
        });
    }
    private static void write(FriendlyByteBuf b,Map<String,Double> values) {
        b.writeVarInt(values.size());
        values.forEach((key,n)->{ b.writeUtf(key,100); b.writeDouble(n); });
    }
    private static Map<String,Double> read(FriendlyByteBuf b) {
        int size=b.readVarInt();
        if (size<0 || size>LIMIT) throw new IllegalArgumentException("Invalid edit size");
        Map<String,Double> out=new HashMap<>();
        for (int i=0;i<size;i++) {
            String k=b.readUtf(100); double n=b.readDouble();
            if (!Double.isFinite(n) || out.put(k,n)!=null) throw new IllegalArgumentException("Invalid edit");
        }
        return Map.copyOf(out);
    }
    public static boolean holding(Player p) { return p!=null && p.getMainHandItem().is(ModItems.TOOL_GUN.get()); }
    // Also intercept the vanilla entity packets on the server, including offhand fallbacks.
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void blockMount(PlayerInteractEvent.EntityInteract e) {
        if (e.getTarget() instanceof VehicleEntity && holding(e.getEntity())) {
            e.setCancellationResult(InteractionResult.CONSUME);
            e.setCanceled(true);
        }
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void blockSpecificMount(PlayerInteractEvent.EntityInteractSpecific e) {
        if (e.getTarget() instanceof VehicleEntity && holding(e.getEntity())) {
            e.setCancellationResult(InteractionResult.CONSUME);
            e.setCanceled(true);
        }
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void blockAttack(AttackEntityEvent e) {
        if (e.getTarget() instanceof VehicleEntity && holding(e.getEntity())) e.setCanceled(true);
    }
    public record Hit(VehicleEntity entity,Vec3 point) {}
    public static Hit aim(Player p) {
        Vec3 start=p.getEyePosition(), end=start.add(p.getLookAngle().scale(24));
        Vec3 stop=p.level().clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getLocation();
        Hit hit=null;
        for (var v:p.level().getEntitiesOfClass(VehicleEntity.class,new AABB(start,stop).inflate(.4))) {
            AABB box=v.getBoundingBox();
            // Physics bounds include air between wheels and the barrel. Match SBW's own interaction ray.
            Vec3 point=v.getPhysicsBoundsOnly()?v.clipVehicleParts(start,stop)
                    :box.contains(start)?start:box.clip(start,stop).orElse(null);
            if (point!=null && !v.isWreck() && v.isAlive() && (hit==null || start.distanceToSqr(point)<start.distanceToSqr(hit.point)))
                hit=new Hit(v,point);
        }
        return hit;
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void join(EntityJoinLevelEvent e) {
        if (!(e.getLevel() instanceof ServerLevel l) || !(e.getEntity() instanceof VehicleEntity v)) return;
        var map=ToolStore.get(l).fleet(v).get(v.getUUID());
        Float saved=((Tuning.Holder)v).dr$takeHealth();
        if (!map.isEmpty()) {
            boolean full=v.getHealth()>=v.getMaxHealth();
            Tuning.install(v,map);
            if (saved!=null && Float.isFinite(saved)) v.setHealth(saved);
            else if (full || v.getHealth()>v.getMaxHealth()) v.setHealth(v.getMaxHealth());
        }
    }
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof ServerPlayer p && e.getTarget() instanceof VehicleEntity v && Tuning.of(v)!=null)
            send(p,v,false,"");
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) ToolStore.get(p.serverLevel()).sessions.remove(p.getUUID());
    }
    private static State state(VehicleEntity v,boolean open,String status) {
        // SBW's stack update may arrive a tick after the editor acknowledgement.
        Map<String,Double> reserves=new HashMap<>();
        if (open) v.getGunDataMap().forEach((name,gun)->{
            String key="reserve."+name;
            if (key.length()<=100 && reserves.size()<LIMIT) reserves.put(key,(double)gun.virtualAmmo.get());
        });
        return new State(v.getId(),v.getUUID(),ToolStore.get((ServerLevel)v.level()).fleet(v).revision,
                Tuning.values(v),open,status,v.getHealth(),reserves,open?Inspection.describe(v,-1):new net.minecraft.nbt.CompoundTag());
    }
    private static void send(ServerPlayer p, VehicleEntity v, boolean open,String status) {
        ModNetwork.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(()->p),state(v,open,status));
    }
    private static void fail(ServerPlayer player,String error) {
        player.displayClientMessage(Component.literal("工具枪 · "+error),true);
    }
    static void handle(ServerPlayer p,Request req) {
        if (!holding(p) || !p.isAlive() || p.isSpectator()) return;
        if (!p.isCreative() && !p.hasPermissions(2)) { fail(p,"需要创造模式或管理员权限"); return; }
        var store=ToolStore.get(p.serverLevel());
        var s=store.session(p);
        long now=p.serverLevel().getGameTime();
        if (s.next>now) return;
        s.next=now+2;
        boolean replay=req.action==Action.UNDO || req.action==Action.REDO;
        boolean fromHud=replay && req.id<0;
        if (fromHud && s.last==null) {fail(p,"请选车后查看历史");return;}
        var entity=fromHud?p.serverLevel().getEntity(s.last):p.serverLevel().getEntity(req.id);
        if (!(entity instanceof VehicleEntity v) || (!fromHud && !v.getUUID().equals(req.uuid)) ||
                v.isWreck() || !v.isAlive() || p.distanceToSqr(v)>32*32) { fail(p,"目标已离开编辑范围"); return; }
        var fleet=store.fleet(v);
        String type=ToolStore.key(v);
        UUID id=v.getUUID();
        boolean direct=req.action==Action.TOOLS || service(req.action) || req.action==Action.OPEN || req.action==Action.COPY || req.action==Action.PASTE;
        if (direct) {
            Hit hit=aim(p);
            if (hit==null || hit.entity!=v) { fail(p,"请瞄准载具"); return; }
            if (service(req.action)) {
                if (!req.values.isEmpty() || !id.equals(s.selected)) {fail(p,"请重新选择载具");return;}
                if (req.revision!=fleet.revision) {send(p,v,true,"车辆已变化，已刷新，请重新确认");return;}
            }
            var sound=switch(req.action){
                case COPY -> ModSounds.TOOL_GUN_COPY;
                case PASTE -> ModSounds.TOOL_GUN_PASTE;
                default -> ModSounds.TOOL_GUN_SELECT;
            };
            p.serverLevel().playSound(null,p.getX(),p.getEyeY(),p.getZ(),sound.get(),SoundSource.PLAYERS,
                    req.action==Action.OPEN?.5f:.65f,1);
            ModNetwork.PACKET_HANDLER.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->p),new Beam(p.getId(),hit.point));
            if (service(req.action)) {
                String result=VehicleService.execute(v,req.action);
                fleet.revision++;
                store.setDirty();
                send(p,v,true,result);
                return;
            }
            if(req.action==Action.OPEN || req.action==Action.TOOLS) {
                s.selected=id;
                s.last=id;
                var response=state(v,true,"已选中载具");
                response.info().putBoolean("Tools",req.action==Action.TOOLS);
                ModNetwork.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(()->p),response);
                return;
            }
            if(req.action==Action.COPY){s.copiedType=type;s.clipboard=Tuning.values(v);fail(p,"已复制当前配置");return;}
            if(!type.equals(s.copiedType)){fail(p,"请先复制同车型参数");return;}
        } else if (!fromHud) {
            if(!id.equals(s.selected)){fail(p,"请重新瞄准载具");return;}
            if(req.revision!=fleet.revision){send(p,v,true,"配置已变化，已刷新，未执行本次操作");return;}
        }
        if(req.action==Action.INSPECT){
            int index=integer(req,"index",fleet.history.size());
            if(index<0)return;
            ModNetwork.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(()->p),
                    new State(v.getId(),id,fleet.revision,Tuning.values(v),false,"",v.getHealth(),Map.of(),Inspection.describe(v,index)));
            return;
        }
        boolean global;
        Map<String,Double> live=new HashMap<>();
        String status;
        try {
            Parameters params=new Parameters(v);
            if(replay){
                boolean redo=req.action==Action.REDO;
                var change=fleet.peek(redo);
                if(change==null)throw new IllegalArgumentException(redo?"没有可重做记录":"没有可撤销记录");
                if(!change.actor().equals(p.getUUID()) && !p.hasPermissions(2))
                    throw new IllegalArgumentException("最新记录属于其他玩家，需管理员处理");
                if(!change.global() && !change.target().equals(id))
                    throw new IllegalArgumentException("请选中记录对应的单车再操作");
                if(fromHud && !change.actor().equals(p.getUUID())) throw new IllegalArgumentException("请在界面确认最新记录");
                global=change.global();
                live.putAll(redo?change.newLive():change.oldLive());
                var expected=redo?change.oldLive():change.newLive();
                for(var item:expected.entrySet()) if(Math.abs(params.defaults.getOrDefault(item.getKey(),-1d)-item.getValue())>.001)
                    throw new IllegalArgumentException("血量或备弹已变化，拒绝覆盖");
                var check=new HashMap<>(change.effective(redo));
                params.checked(check,global);
                validate(v,check);
                fleet.move(redo);
                status=redo?"已重做":"已撤销";
            } else {
                global=req.action==Action.TYPE || req.action==Action.KEEP;
                var current=fleet.get(id);
                Map<String,Double> incoming=req.action==Action.PASTE?s.clipboard:req.values;
                if(req.action==Action.CLEAR){
                    if(!fleet.singles.containsKey(id))throw new IllegalArgumentException("该车已继承车型配置");
                    incoming=fleet.common;
                } else if(req.action==Action.RESTORE){
                    int index=integer(req,"index",fleet.history.size()), category=integer(req,"category",8);
                    if(index<0 || category<0)throw new IllegalArgumentException("记录或分类无效");
                    var old=fleet.history.get(index);
                    if(!old.global() && !old.target().equals(id))throw new IllegalArgumentException("请选中记录对应的单车");
                    var before=old.removed()!=null && old.removed().containsKey(id)
                            ?old.removed().get(id):old.effective(false);
                    incoming=new HashMap<>(current);
                    for(var field:params.fields.values()) if(field.category()==category && !field.derived()){
                        incoming.remove(field.key());
                        if(before.containsKey(field.key())) incoming.put(field.key(),before.get(field.key()));
                    }
                }
                var next=params.checked(incoming,global);
                var priorLive=new HashMap<String,Double>();
                for(String k:List.copyOf(next.keySet())) if(params.fields.get(k).live()){
                    double n=next.remove(k);
                    if(n!=params.defaults.get(k)){live.put(k,n);priorLive.put(k,params.defaults.get(k));}
                }
                if(!global && !live.containsKey("hp")) {
                    double max=next.getOrDefault("maxHp",params.defaults.get("maxHp"));
                    if(v.getHealth()>max) {priorLive.put("hp",(double)v.getHealth());live.put("hp",max);}
                }
                if(global && (req.action==Action.KEEP || fleet.singles.isEmpty()) && next.equals(fleet.common)
                        || !global && req.action!=Action.CLEAR && current.equals(next) && live.isEmpty())
                    throw new IllegalArgumentException("参数没有变化");
                validate(v,next);
                var config=!global && (req.action==Action.CLEAR || next.equals(fleet.common))?null:Map.copyOf(next);
                var removed=req.action==Action.TYPE?fleet.singles:null;
                var edit=new ToolStore.Change(id,p.getUUID(),p.getGameProfile().getName(),System.currentTimeMillis(),req.action.name(),global,
                        global?fleet.common:fleet.singles.get(id),config,global?Map.of():fleet.common,removed,Map.copyOf(priorLive),Map.copyOf(live));
                fleet.commit(edit);
                status=switch(req.action){
                    case KEEP -> "整型已更新，保留 "+fleet.singles.size()+" 辆例外";
                    case TYPE -> "已应用至本存档同车型";
                    case CLEAR -> "单车覆盖已清除";
                    case RESTORE -> "该分类已恢复到本车";
                    default -> "已应用至当前载具";
                };
            }
        } catch (IllegalArgumentException ex) {
            String reason=ex.getMessage();
            send(p,v,false,reason==null || reason.length()>100?"参数不合法":reason); return;
        }
        store.setDirty();
        s.last=id;
        if(global){
            for(var level:p.serverLevel().getServer().getAllLevels())
                for(var other:level.getAllEntities()) if(other instanceof VehicleEntity car && car.getType()==v.getType()) refresh(car,fleet);
        } else refresh(v,fleet);
        live.forEach((k,n)->{
            if(k.equals("hp")) v.setHealth(n.floatValue());
            else v.modifyGunData(k.substring("reserve.".length()),g->{g.virtualAmmo.set(n.intValue());g.cachedBackupAmmo=-1;});
        });
        if(!direct && !fromHud) send(p,v,true,status);
        else fail(p,status);
    }
    private static int integer(Request req,String name,int limit) {
        double n=req.values.getOrDefault(name,-1d);
        return n==Math.rint(n) && n>=0 && n<limit?(int)n:-1;
    }
    private static void validate(VehicleEntity v,Map<String,Double> next) {
        if(next.size()>LIMIT) throw new IllegalArgumentException("覆盖项过多");
        try { if(!next.isEmpty())new Tuning(next).apply(Tuning.original(v)); }
        catch(RuntimeException ex){throw new IllegalArgumentException("载具配置无法装配",ex);}
    }
    private static void refresh(VehicleEntity v,ToolStore.Fleet fleet) {
        boolean full=v.getHealth()>=v.getMaxHealth();
        Tuning.install(v,fleet.get(v.getUUID()));
        if (full || v.getHealth()>v.getMaxHealth()) v.setHealth(v.getMaxHealth());
        ModNetwork.PACKET_HANDLER.send(PacketDistributor.TRACKING_ENTITY.with(()->v),state(v,false,""));
    }
}
