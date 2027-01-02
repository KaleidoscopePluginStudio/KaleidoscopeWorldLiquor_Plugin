package ict.minesunshineone.worldliquor.block;

import net.kaleidoscope.lib.compat.CompatLoader;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/** Main-side bridge isolating MC 26.3 / NMS block & chair-seat calls into the compat sourceSet. */
public interface WorldLiquorBlockBridge {
    WorldLiquorBlockBridge INSTANCE = CompatLoader.create(
            "ict.minesunshineone.worldliquor.block.compat.WorldLiquorBlockCompat", WorldLiquorBlockBridge.class);

    Entity mountWorldLiquorChairSeat(Player actor, double x, int blockY, double z, float yaw);

    void beforeRemoveWorldLiquorChairSeat(Entity entity);

    boolean isRedstoneConductor(Object level, Object pos);

    Object pickupFixedChairWater(Object[] args);
}
