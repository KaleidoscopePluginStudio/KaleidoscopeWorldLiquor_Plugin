package ict.minesunshineone.tavern.block.entity;

import ict.minesunshineone.tavern.block.WorldLiquorBlockBridge;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/** The stock World Liquor chair uses the source entity's native dismount hook, not CE's generic seat exit. */
public final class WorldLiquorChairSeat {
    private WorldLiquorChairSeat() { }

    static Entity mount(Player actor, double x, int blockY, double z) {
        return WorldLiquorBlockBridge.INSTANCE.mountWorldLiquorChairSeat(actor, x, blockY, z);
    }

    public static void beforeRemove(Entity entity) {
        WorldLiquorBlockBridge.INSTANCE.beforeRemoveWorldLiquorChairSeat(entity);
    }
}
