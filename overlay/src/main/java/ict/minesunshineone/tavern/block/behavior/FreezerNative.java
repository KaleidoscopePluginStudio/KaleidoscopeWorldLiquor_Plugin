package ict.minesunshineone.tavern.block.behavior;

import net.momirealms.craftengine.bukkit.util.LocationUtils;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent;
import net.momirealms.craftengine.core.block.*;
import net.momirealms.craftengine.core.util.Direction;
import net.momirealms.craftengine.proxy.minecraft.world.level.BlockGetterProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.block.state.BlockStateProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.block.state.BlockBehaviourProxy;
import net.momirealms.craftengine.proxy.minecraft.world.phys.AABBProxy;
import net.momirealms.craftengine.proxy.minecraft.world.phys.shapes.ShapesProxy;
import org.bukkit.event.*;
import java.lang.reflect.Method;
import java.util.*;

public final class FreezerNative implements Listener,AutoCloseable {
    private static final Method CONDUCTOR=conductor();
    private record Shape(Object shape) implements BlockShape {
        @Override public Object getShape(Object block,Object state,Object level,Object pos,Object context) { return shape; }
        @Override public Object getCollisionShape(Object block,Object state,Object level,Object pos,Object context) { return shape; }
        @Override public Object getSupportShape(Object block,Object state,Object level,Object pos) { return shape; }
    }
    private record Binding(DelegatingBlock block,Object state,BlockShape previous,Shape installed,boolean collision) { }
    private final List<Binding> bindings=new ArrayList<>();
    @EventHandler(priority=EventPriority.MONITOR)
    public synchronized void rebind(CraftEngineReloadEvent event) {
        close();
        for (var definition:CraftEngineBlocks.loadedBlocks().values()) if (definition.defaultState().behavior().getFirst(FreezerBehavior.class)!=null)
            for (var state:definition.variantProvider().states()) {
                Direction facing=state.get(state.<Direction>getProperty("facing"));
                double[] bounds=ict.minesunshineone.tavern.recipe.FreezerLayout.bounds(facing);
                Object box=ShapesProxy.INSTANCE.create(AABBProxy.INSTANCE.newInstance(bounds[0]/16,bounds[1]/16,bounds[2]/16,bounds[3]/16,bounds[4]/16,bounds[5]/16));
                Object nativeState=state.customBlockState().minecraftState(); var owner=(DelegatingBlock)BlockStateUtils.getBlockOwner(nativeState);
                Shape installed=new Shape(box); bindings.add(new Binding(owner,nativeState,owner.shapeDelegate().value(),installed,BlockBehaviourProxy.INSTANCE.hasCollision(owner)));
                owner.shapeDelegate().bindValue(installed); BlockBehaviourProxy.INSTANCE.setHasCollision(owner,true); BlockBehaviourProxy.BlockStateBaseProxy.INSTANCE.initCache(nativeState);
            }
    }
    @Override public synchronized void close() {
        for (Binding binding:bindings.reversed()) if (binding.block.shapeDelegate().value()==binding.installed) {
            binding.block.shapeDelegate().bindValue(binding.previous); BlockBehaviourProxy.INSTANCE.setHasCollision(binding.block,binding.collision);
            BlockBehaviourProxy.BlockStateBaseProxy.INSTANCE.initCache(binding.state);
        }
        bindings.clear();
    }
    public static boolean blocked(Object level,Object pos) {
        Object above=LocationUtils.above(pos), state=BlockGetterProxy.INSTANCE.getBlockState(level,above);
        try { return (boolean)CONDUCTOR.invoke(state,level,above); } catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }
    private static Method conductor() {
        try { return BlockStateProxy.CLASS.getMethod("isRedstoneConductor",Class.forName("net.minecraft.world.level.BlockGetter"),Class.forName("net.minecraft.core.BlockPos")); }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Missing native freezer conductor predicate",error); }
    }
}
