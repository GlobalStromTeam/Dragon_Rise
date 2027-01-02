package com.redabysslucia.dragonrise_reforge.toolgun;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** Overworld storage spans dimensions but belongs to just one save. Empty individual entries mask a type edit. */
public final class ToolStore extends SavedData {
    private final Map<String,Fleet> fleets=new HashMap<>();
    final Map<UUID,Session> sessions=new HashMap<>();

    static class Fleet {
        Map<String,Double> common=Map.of();
        Map<UUID,Map<String,Double>> singles=new HashMap<>();
        long revision;
        final List<Change> history=new ArrayList<>();
        int cursor;
        void commit(Change change) {
            history.subList(cursor,history.size()).clear();
            history.add(change);
            if (history.size()>20) history.remove(0);
            cursor=history.size();
            change.set(this,true);
        }
        Change peek(boolean redo) {
            int index=redo?cursor:cursor-1;
            return index<0 || index>=history.size()?null:history.get(index);
        }
        void move(boolean redo) {
            Objects.requireNonNull(peek(redo)).set(this,redo);
            cursor+=redo?1:-1;
        }
        Map<String,Double> get(UUID id) { return singles.getOrDefault(id,common); }
    }
    static class Session {
        long next, lastService;
        String copiedType;
        Map<String,Double> clipboard;
        UUID last;
        UUID selected;
    }
    // A missing single means inherit. An explicit empty map masks a nonempty model configuration.
    record Change(UUID target, UUID actor, String player, long time, String action, boolean global,
                  Map<String,Double> before, Map<String,Double> after, Map<String,Double> inherited,
                  Map<UUID,Map<String,Double>> removed, Map<String,Double> oldLive,Map<String,Double> newLive) {
        void set(Fleet f,boolean forward) {
            var config=forward?after:before;
            if (global) {
                f.common=config;
                if (removed!=null) f.singles=forward?new HashMap<>():new HashMap<>(removed);
            } else if (config==null) f.singles.remove(target);
            else f.singles.put(target,config);
            f.revision++;
        }
        Map<String,Double> effective(boolean forward) {
            var value=forward?after:before;
            var out=new TreeMap<>(value==null?inherited:value);
            out.putAll(forward?newLive:oldLive);
            return out;
        }
        CompoundTag description() {
            var n=new CompoundTag();
            n.putUUID("Target",target); n.putUUID("Actor",actor);
            n.putString("Player",player); n.putLong("Time",time);
            n.putString("Action",action); n.putBoolean("Global",global);
            n.putInt("Exceptions",removed==null?0:removed.size());
            return n;
        }
        CompoundTag save() {
            var n=description();
            if (before!=null) n.put("Before",tag(before));
            if (after!=null) n.put("After",tag(after));
            n.put("Inherited",tag(inherited));
            n.put("OldLive",tag(oldLive));n.put("NewLive",tag(newLive));
            if(removed!=null) {
                var singles=new CompoundTag();
                removed.forEach((id,map)->singles.put(id.toString(),tag(map)));
                n.put("Removed",singles);
            }
            return n;
        }
        static Change load(CompoundTag n) {
            Map<UUID,Map<String,Double>> removed=null;
            if(n.contains("Removed")) {
                removed=new HashMap<>();
                var singles=n.getCompound("Removed");
                for(String k:singles.getAllKeys()) removed.put(UUID.fromString(k),read(singles.getCompound(k)));
            }
            return new Change(n.getUUID("Target"),n.getUUID("Actor"),n.getString("Player"),n.getLong("Time"),
                    n.getString("Action"),n.getBoolean("Global"),n.contains("Before")?read(n.getCompound("Before")):null,
                    n.contains("After")?read(n.getCompound("After")):null,read(n.getCompound("Inherited")),removed,
                    read(n.getCompound("OldLive")),read(n.getCompound("NewLive")));
        }
    }

    static ToolStore get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                ToolStore::load,ToolStore::new,"dragonrise_vehicle_tuning");
    }
    static String key(VehicleEntity v) { return EntityType.getKey(v.getType()).toString(); }
    Fleet fleet(VehicleEntity v) { return fleet(key(v)); }
    Fleet fleet(String key) { return fleets.computeIfAbsent(key,k -> new Fleet()); }
    Session session(ServerPlayer p) { return sessions.computeIfAbsent(p.getUUID(),k -> new Session()); }

    static ToolStore load(CompoundTag root) {
        ToolStore store=new ToolStore();
        for (String key:root.getAllKeys()) {
            CompoundTag data=root.getCompound(key), singles=data.getCompound("Vehicles");
            Fleet fleet=new Fleet();
            fleet.common=read(data.getCompound("Type"));
            for (String id:singles.getAllKeys()) {
                try { fleet.singles.put(UUID.fromString(id),read(singles.getCompound(id))); }
                catch (IllegalArgumentException ignored) {}
            }
            fleet.revision=data.getLong("Revision");
            var edits=data.getList("History",10);
            for(int i=Math.max(0,edits.size()-20);i<edits.size();i++) fleet.history.add(Change.load(edits.getCompound(i)));
            fleet.cursor=Math.max(0,Math.min(data.getInt("Cursor"),fleet.history.size()));
            store.fleets.put(key,fleet);
        }
        return store;
    }
    public static Map<String,Double> read(CompoundTag tag) {
        Map<String,Double> map=new HashMap<>();
        for (String key:tag.getAllKeys()) if (Double.isFinite(tag.getDouble(key))) map.put(key,tag.getDouble(key));
        return Map.copyOf(map);
    }
    static CompoundTag tag(Map<String,Double> map) {
        CompoundTag tag=new CompoundTag();
        map.forEach(tag::putDouble);
        return tag;
    }
    @Override public CompoundTag save(CompoundTag root) {
        fleets.forEach((key,fleet) -> {
            if (fleet.common.isEmpty() && fleet.singles.isEmpty() && fleet.history.isEmpty()) return;
            CompoundTag data=new CompoundTag(), singles=new CompoundTag();
            data.put("Type",tag(fleet.common));
            data.putLong("Revision",fleet.revision);data.putInt("Cursor",fleet.cursor);
            var edits=new net.minecraft.nbt.ListTag();
            fleet.history.forEach(edit->edits.add(edit.save()));
            data.put("History",edits);
            fleet.singles.forEach((id,map)->singles.put(id.toString(),tag(map)));
            data.put("Vehicles",singles);
            root.put(key,data);
        });
        return root;
    }
}
