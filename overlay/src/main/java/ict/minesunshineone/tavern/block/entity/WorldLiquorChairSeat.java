package ict.minesunshineone.tavern.block.entity;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;

/** The stock World Liquor chair uses the source entity's native dismount hook, not CE's generic seat exit. */
public final class WorldLiquorChairSeat extends Display.ItemDisplay {
    private static final Direction[] EXIT_ORDER={Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST};

    private WorldLiquorChairSeat(ServerLevel world){super(EntityTypes.ITEM_DISPLAY,world);}

    static Entity mount(Player actor,double x,int blockY,double z){
        var rider=((CraftPlayer)actor).getHandle();
        if(!(rider.level() instanceof ServerLevel world)||rider.isPassenger())return null;
        var seat=new WorldLiquorChairSeat(world);
        // Zero-height display, with the same native passenger offset as the old ChairEntity.
        seat.snapTo(x,blockY+.9,z,0,0);
        var entity=seat.getBukkitEntity();entity.setPersistent(false);
        if(!world.addFreshEntity(seat,CreatureSpawnEvent.SpawnReason.CUSTOM))return null;
        if(entity.addPassenger(actor))return entity;
        seat.discard();return null;
    }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider){
        var boundingBox=rider.getBoundingBox();var mountedAt=rider.position();
        for(var direction:EXIT_ORDER){
            var candidate=new Vec3(getX()+direction.getStepX(),getY(),getZ()+direction.getStepZ());
            var moved=boundingBox.move(candidate.subtract(mountedAt));
            // Native exits are synchronous. Do not read a foreign/unloaded chunk, and do not
            // prefer a later direction when the higher-priority one could not be checked.
            if(!collisionNeighborhoodReadable(moved))return super.getDismountLocationForPassenger(rider);
            if(level().noCollision(rider,moved))return candidate.add(0,.1,0);
        }
        return super.getDismountLocationForPassenger(rider);
    }

    private boolean collisionNeighborhoodReadable(AABB box){
        // Collision traversal can include neighboring shapes outside the precise box.
        var world=getBukkitEntity().getWorld();
        for(int x=Mth.floor(box.minX-1.000001)>>4,maxX=Mth.floor(box.maxX+1.000001)>>4;x<=maxX;x++)
            for(int z=Mth.floor(box.minZ-1.000001)>>4,maxZ=Mth.floor(box.maxZ+1.000001)>>4;z<=maxZ;z++)
                if(!Bukkit.isOwnedByCurrentRegion(world,x,z)||!world.isChunkLoaded(x,z))return false;
        return true;
    }

    @Override public void tick(){
        super.tick();
        if(tickCount>1&&getPassengers().isEmpty())discard();
    }

    public static void beforeRemove(Entity entity){
        if(entity instanceof CraftEntity craft&&craft.getHandle() instanceof WorldLiquorChairSeat)entity.eject();
    }
}
