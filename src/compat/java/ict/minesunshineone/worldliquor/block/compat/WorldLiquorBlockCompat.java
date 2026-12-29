package ict.minesunshineone.worldliquor.block.compat;

import ict.minesunshineone.worldliquor.block.WorldLiquorBlockBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.bukkit.util.LocationUtils;
import net.momirealms.craftengine.proxy.minecraft.world.entity.EntityTypesProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.BlockGetterProxy;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;

/** Multi-version (1.21.1-26.3) NMS bridge for World Liquor blocks and directional chair seats. */
public final class WorldLiquorBlockCompat implements WorldLiquorBlockBridge {
    private static final Object DUMMY_LEVEL_ACCESSOR = resolveDummyLevelAccessor();

    private static Object resolveDummyLevelAccessor() {
        for (String name : new String[]{
                "org.bukkit.craftbukkit.util.DummyLevelAccessor",
                "org.bukkit.craftbukkit.util.DummyGeneratorAccess"}) {
            try {
                return Class.forName(name).getField("INSTANCE").get(null);
            } catch (ReflectiveOperationException ignored) {
                // Try fallback name for MC 1.21.1-1.21.11
            }
        }
        return null;
    }

    public WorldLiquorBlockCompat() { }

    @Override
    public Entity mountWorldLiquorChairSeat(Player actor, double x, int blockY, double z, float yaw) {
        var rider = ((CraftPlayer) actor).getHandle();
        if (!(((net.minecraft.world.entity.Entity) rider).level() instanceof ServerLevel world) || rider.isPassenger()) {
            return null;
        }
        WorldLiquorChairSeatEntity seat = new WorldLiquorChairSeatEntity(world);
        // Zero-height display, with the same native passenger offset as the old ChairEntity.
        seat.setPos(x, blockY + .9, z);
        seat.setYRot(yaw);
        seat.setXRot(0);
        Entity entity = seat.getBukkitEntity();
        entity.setPersistent(false);
        if (!world.addFreshEntity(seat, CreatureSpawnEvent.SpawnReason.CUSTOM)) {
            return null;
        }
        if (entity.addPassenger(actor)) {
            return entity;
        }
        seat.discard();
        return null;
    }

    @Override
    public void beforeRemoveWorldLiquorChairSeat(Entity entity) {
        if (entity instanceof CraftEntity craft && craft.getHandle() instanceof WorldLiquorChairSeatEntity) {
            entity.eject();
        }
    }

    @Override
    public boolean isRedstoneConductor(Object level, Object pos) {
        Object above = LocationUtils.above(pos);
        BlockState state = (BlockState) BlockGetterProxy.INSTANCE.getBlockState(level, above);
        return state.isRedstoneConductor((BlockGetter) level, (BlockPos) above);
    }

    @Override
    public Object pickupFixedChairWater(Object[] args) {
        // Keep the serialized waterlogged=true/false tokens but bypass CE's automatically appended Boolean behavior.
        // The BucketPickup signature is (rider, world, pos, current state).
        if (args.length != 4 || !(args[1] instanceof LevelAccessor world)
                || !(args[2] instanceof BlockPos pos) || !(args[3] instanceof BlockState raw)) {
            return ItemStack.EMPTY;
        }
        var state = BlockStateUtils.getOptionalCustomBlockState(raw).orElse(null);
        if (state == null || !state.owner().value().id().asString().startsWith("kaleidoscope_world_liquor:bar_stool_")) {
            return ItemStack.EMPTY;
        }
        var legacy = state.<String>getProperty("waterlogged");
        if (!"true".equals(state.get(legacy))) {
            return ItemStack.EMPTY;
        }
        // CraftBukkit asks with a read-only singleton before firing the real bucket-fill event.
        if (DUMMY_LEVEL_ACCESSOR != null && world == DUMMY_LEVEL_ACCESSOR) {
            return new ItemStack(Items.WATER_BUCKET);
        }
        if (world.getBlockState(pos) != raw) {
            return ItemStack.EMPTY;
        }
        var dry = (BlockState) state.with(legacy, "false").customBlockState().minecraftState();
        return world.setBlock(pos, dry, 3) ? new ItemStack(Items.WATER_BUCKET) : ItemStack.EMPTY;
    }

    private static final class WorldLiquorChairSeatEntity extends Display.ItemDisplay {
        private static final Direction[] EXIT_ORDER = {
                Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
        };

        @SuppressWarnings("unchecked")
        private WorldLiquorChairSeatEntity(ServerLevel world) {
            super((EntityType<Display.ItemDisplay>) EntityTypesProxy.ITEM_DISPLAY, world);
        }

        @Override
        public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
            AABB boundingBox = rider.getBoundingBox();
            Vec3 mountedAt = rider.position();
            for (Direction direction : EXIT_ORDER) {
                Vec3 candidate = new Vec3(getX() + direction.getStepX(), getY(), getZ() + direction.getStepZ());
                AABB moved = boundingBox.move(candidate.subtract(mountedAt));
                // Native exits are synchronous. Do not read a foreign/unloaded chunk, and do not
                // prefer a later direction when the higher-priority one could not be checked.
                if (!collisionNeighborhoodReadable(moved)) {
                    return super.getDismountLocationForPassenger(rider);
                }
                if (level().noCollision(rider, moved)) {
                    return candidate.add(0, .1, 0);
                }
            }
            return super.getDismountLocationForPassenger(rider);
        }

        private boolean collisionNeighborhoodReadable(AABB box) {
            // Collision traversal can include neighboring shapes outside the precise box.
            var world = getBukkitEntity().getWorld();
            for (int x = Mth.floor(box.minX - 1.000001) >> 4, maxX = Mth.floor(box.maxX + 1.000001) >> 4; x <= maxX; x++) {
                for (int z = Mth.floor(box.minZ - 1.000001) >> 4, maxZ = Mth.floor(box.maxZ + 1.000001) >> 4; z <= maxZ; z++) {
                    if (!Bukkit.isOwnedByCurrentRegion(world, x, z) || !world.isChunkLoaded(x, z)) {
                        return false;
                    }
                }
            }
            return true;
        }

        @Override
        public void tick() {
            super.tick();
            if (this.tickCount > 1 && getPassengers().isEmpty()) {
                discard();
            }
        }
    }
}
