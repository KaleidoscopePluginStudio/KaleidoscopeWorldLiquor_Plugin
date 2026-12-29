package ict.minesunshineone.worldliquor.block.behavior;

import ict.minesunshineone.tavern.block.NativeShapeBindings;
import ict.minesunshineone.worldliquor.block.WorldLiquorBlockBridge;
import ict.minesunshineone.worldliquor.recipe.FreezerLayout;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.core.block.DelegatingBlock;
import net.momirealms.craftengine.proxy.minecraft.world.phys.AABBProxy;
import net.momirealms.craftengine.proxy.minecraft.world.phys.shapes.ShapesProxy;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public final class FreezerNative implements Listener, AutoCloseable {
    private final NativeShapeBindings bindings = new NativeShapeBindings();

    @EventHandler(priority = EventPriority.MONITOR)
    public synchronized void rebind(CraftEngineReloadEvent event) {
        close();
        Object body = ShapesProxy.INSTANCE.create(AABBProxy.INSTANCE.newInstance(0, 0, 0, 1, FreezerLayout.BODY_HEIGHT, 1));
        var shape = new NativeShapeBindings.Fixed(body, body);
        for (var definition : CraftEngineBlocks.loadedBlocks().values()) {
            if (definition.defaultState().behavior().getFirst(FreezerBehavior.class) == null) continue;
            for (var state : definition.variantProvider().states()) {
                Object raw = state.customBlockState().minecraftState();
                bindings.add((DelegatingBlock) BlockStateUtils.getBlockOwner(raw), raw, shape, true);
            }
        }
        bindings.install();
    }

    @Override public synchronized void close() { bindings.close(); }

    public static boolean blocked(Object level, Object pos) {
        return WorldLiquorBlockBridge.INSTANCE.isRedstoneConductor(level, pos);
    }
}
