package ict.minesunshineone.worldliquor.block;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/** Main-side bridge isolating MC 26.3 / NMS block & chair-seat calls into the compat sourceSet. */
public interface WorldLiquorBlockBridge {
    WorldLiquorBlockBridge INSTANCE = load();

    Entity mountWorldLiquorChairSeat(Player actor, double x, int blockY, double z, float yaw);

    void beforeRemoveWorldLiquorChairSeat(Entity entity);

    boolean isRedstoneConductor(Object level, Object pos);

    Object pickupFixedChairWater(Object[] args);

    private static WorldLiquorBlockBridge load() {
        try {
            Class<?> impl = Class.forName("ict.minesunshineone.worldliquor.block.compat.WorldLiquorBlockCompat");
            return (WorldLiquorBlockBridge) impl.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot load WorldLiquorBlockCompat", error);
        }
    }
}
