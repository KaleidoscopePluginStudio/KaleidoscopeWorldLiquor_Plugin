package ict.minesunshineone.tavern.effect;

import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import net.momirealms.craftengine.proxy.minecraft.world.entity.EntityProxy;
import net.momirealms.craftengine.proxy.minecraft.network.syncher.SynchedEntityDataProxy;
import net.momirealms.craftengine.proxy.minecraft.network.protocol.game.ClientboundSetEntityDataPacketProxy;
import org.bukkit.entity.Entity;
import java.lang.reflect.*;
import java.util.*;

final class EntityFlagPackets {
    static final Class<?> ENEMY=type("net.minecraft.world.entity.monster.Enemy");
    private static final Object FLAGS=accessor();
    static final int FLAGS_ID=SynchedEntityDataProxy.DataValueProxy.INSTANCE.getId(SynchedEntityDataProxy.DataValueProxy.INSTANCE.create(FLAGS,(byte)0));
    private EntityFlagPackets() { }
    static boolean enemy(Entity entity) { return ENEMY.isInstance(CraftEntityProxy.INSTANCE.getEntity(entity)); }
    static byte flags(Entity entity) { return SynchedEntityDataProxy.INSTANCE.get(EntityProxy.INSTANCE.getEntityData(CraftEntityProxy.INSTANCE.getEntity(entity)),FLAGS); }
    static byte overlay(byte base,boolean glowing) { return WorldLiquorRules.glow(base,glowing); }
    static Object value(byte flags) {return SynchedEntityDataProxy.DataValueProxy.INSTANCE.create(FLAGS,flags);}
    static Object packet(int id,byte flags) { return ClientboundSetEntityDataPacketProxy.INSTANCE.newInstance(id,List.of(SynchedEntityDataProxy.DataValueProxy.INSTANCE.create(FLAGS,flags))); }
    static Object replace(Object packet,int index,Object original,byte flags) {
        var values=new ArrayList<>(ClientboundSetEntityDataPacketProxy.INSTANCE.getPackedItems(packet));
        values.set(index,SynchedEntityDataProxy.DataValueProxy.INSTANCE.newInstance(FLAGS_ID,SynchedEntityDataProxy.DataValueProxy.INSTANCE.getSerializer(original),flags));
        return ClientboundSetEntityDataPacketProxy.INSTANCE.newInstance(ClientboundSetEntityDataPacketProxy.INSTANCE.getId(packet),values);
    }
    private static Object accessor() {
        try { Field field=type("net.minecraft.world.entity.Entity").getDeclaredField("DATA_SHARED_FLAGS_ID");field.setAccessible(true);return field.get(null); }
        catch(ReflectiveOperationException error) { throw new IllegalStateException("Missing native entity flags",error); }
    }
    private static Class<?> type(String name) { try {return Class.forName(name);}catch(ClassNotFoundException error){throw new IllegalStateException(error);} }
}
