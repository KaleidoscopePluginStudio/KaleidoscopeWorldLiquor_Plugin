package ict.minesunshineone.worldliquor.loot;

import java.util.Set;
import java.util.function.Consumer;
import net.kaleidoscope.lib.compat.CompatLoader;
import org.bukkit.entity.LivingEntity;

/** Main-side bridge isolating NMS LootContext/LootTable calls into compat sourceSet. */
public interface WorldLiquorLootBridge {
    WorldLiquorLootBridge INSTANCE = CompatLoader.create(
            "ict.minesunshineone.worldliquor.loot.compat.WorldLiquorLootCompat", WorldLiquorLootBridge.class);

    Object lootContextRandom(Object nmsContext);

    float nextRandomFloat(Object nmsRandom);

    Set<Object> visitedElements(Object nmsContext);

    void rollVanillaRaw(Object nmsTable, Object nmsContext, Consumer<Object> consumer);

    LivingEntity findVanillaHolder(Object nmsContext, java.util.function.ToIntFunction<LivingEntity> amplifierLookup);

    Object unwrapFishingOwner(Object nativeEntity);

    Object lastHurtByPlayer(Object nativeEntity);

    boolean isLivingEntity(Object nativeEntity);
}
