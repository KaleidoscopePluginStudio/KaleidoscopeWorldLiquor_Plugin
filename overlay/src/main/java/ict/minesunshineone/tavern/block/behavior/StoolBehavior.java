package ict.minesunshineone.tavern.block.behavior;

import ict.minesunshineone.tavern.block.WorldLiquorBlockBridge;
import ict.minesunshineone.tavern.block.entity.StoolController;
import ict.minesunshineone.tavern.item.StoolSeats;
import net.momirealms.craftengine.bukkit.block.behavior.WaterloggedBlockBehavior;
import net.momirealms.craftengine.bukkit.plugin.BukkitCraftEngine;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.proxy.minecraft.world.level.LevelAccessorProxy;
import net.momirealms.craftengine.proxy.minecraft.world.level.material.FluidsProxy;
import net.momirealms.craftengine.core.block.*;
import net.momirealms.craftengine.core.block.behavior.EntityBlock;
import net.momirealms.craftengine.core.block.entity.*;
import net.momirealms.craftengine.core.entity.player.InteractionResult;
import net.momirealms.craftengine.core.entity.player.InteractionHand;
import net.momirealms.craftengine.core.entity.seat.SeatConfig;
import net.momirealms.craftengine.core.plugin.config.ConfigSection;
import net.momirealms.craftengine.core.util.Direction;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.core.world.context.*;
import net.momirealms.craftengine.libraries.antigrieflib.Flag;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;

/** CE supplies mounting, dismounting and waterlogging; the block owns its seat lifecycle. */
public class StoolBehavior extends WaterloggedBlockBehavior implements EntityBlock {
    protected final StoolSeats seats;
    protected final SeatConfig seat;
    public final Key body;
    private final boolean fixedWorldLiquorChair;
    private int controllerId;
    public StoolBehavior(BlockDefinition definition, StoolSeats seats, ConfigSection config) {
        super(definition, isFixedChair(definition)?null:definition.defaultState().getProperty("waterlogged"));
        this.seats=seats;
        fixedWorldLiquorChair=isFixedChair(definition);
        if(fixedWorldLiquorChair&&!(definition.defaultState().getProperty("waterlogged") instanceof ict.minesunshineone.tavern.compat.FixedChairWaterProperty))
            throw new IllegalArgumentException("Missing the fixed World Liquor legacy water property");
        String model=config.getString("body","");body=model.isEmpty()?null:Key.of(model);
        this.seat=SeatConfig.fromConfig(config.getNonNullValue("seat","map"));
        var position=seat.position();
        // Keep mounting inside the block's owning chunk, including boundary blocks.
        if(!Float.isFinite(position.x)||!Float.isFinite(position.y)||!Float.isFinite(position.z)||!Float.isFinite(seat.yRot())
                ||Math.abs(position.x)>=.5||Math.abs(position.z)>=.5||position.y<-.6||position.y>1.4
                ||!Float.isNaN(seat.forcePlayerRotation())&&!Float.isFinite(seat.forcePlayerRotation()))throw new IllegalArgumentException("Invalid stool seat position/rotation");
    }
    private static boolean isFixedChair(BlockDefinition definition){
        return definition.id().asString().startsWith("kaleidoscope_world_liquor:bar_stool_");
    }
    @Override public void initControllerId(int id){controllerId=id;}
    @Override public BlockEntityController createBlockEntityController(BlockEntity entity){return new StoolController(entity,seats,seat,body);}
    @Override public InteractionResult useOnBlock(UseOnContext context,ImmutableBlockState state){
        if(body!=null)return useWithoutItem(context,state);
        // Route the fixed-height chair directly: CE's composite can collapse the empty-hand fallback into PASS.
        return context.getHand()==InteractionHand.MAIN_HAND&&context.getItem().isEmpty()
                &&!context.isSecondaryUseActive()?useWithoutItem(context,state):InteractionResult.PASS;
    }
    @Override public ImmutableBlockState updateStateForPlacement(BlockPlaceContext context,ImmutableBlockState state) {
        // The pinned World Liquor ChairBlock only defines FACING. Keep the legacy wet
        // states registered for old saves, but do not create a new wet fixed chair.
        var next=fixedWorldLiquorChair?state.with(state.<String>getProperty("waterlogged"),"false"):super.updateStateForPlacement(context,state);
        return next.with(next.<Direction>getProperty("facing"),context.getHorizontalDirection().opposite());
    }
    @Override public Object updateShape(Object block, Object[] args) {
        if (!fixedWorldLiquorChair) return super.updateShape(block, args);
        // These chairs use a legacy string flag, not CE's Boolean waterloggedProperty.
        // Existing wet saves still need a fluid tick when an adjacent block changes.
        var state = BlockStateUtils.getOptionalCustomBlockState(args[0]).orElse(null);
        if (state != null && "true".equals(state.get(state.<String>getProperty("waterlogged")))) {
            LevelAccessorProxy.INSTANCE.scheduleTick$1(args[updateShape$level], args[updateShape$blockPos], FluidsProxy.WATER, 5);
        }
        return args[0];
    }
    @Override public boolean canPlaceLiquid(Object block,Object[] args) {
        return !fixedWorldLiquorChair&&super.canPlaceLiquid(block,args);
    }
    @Override public boolean placeLiquid(Object block,Object[] args) {
        return !fixedWorldLiquorChair&&super.placeLiquid(block,args);
    }
    @Override public Object pickupBlock(Object block,Object[] args) {
        if(!fixedWorldLiquorChair)return super.pickupBlock(block,args);
        return WorldLiquorBlockBridge.INSTANCE.pickupFixedChairWater(args);
    }
    @Override public InteractionResult useWithoutItem(UseOnContext context,ImmutableBlockState state) {
        if(!seats.active()||context.getPlayer()==null)return InteractionResult.PASS;
        if(body==null&&(context.getHand()!=InteractionHand.MAIN_HAND||!context.getItem().isEmpty()||context.isSecondaryUseActive()
                ||context.getPlayer().platformPlayer() instanceof org.bukkit.entity.Player rider&&rider.isInsideVehicle()))
            return InteractionResult.PASS;
        var player=(org.bukkit.entity.Player)context.getPlayer().platformPlayer();var pos=context.getClickedPos();
        var world=(org.bukkit.World)context.getLevel().platformWorld();
        if(!Bukkit.isOwnedByCurrentRegion(player)||!Bukkit.isOwnedByCurrentRegion(world,pos.x()>>4,pos.z()>>4)
                ||player.getGameMode()==GameMode.SPECTATOR||!BukkitCraftEngine.instance().antiGriefProvider().test(player,Flag.INTERACT,new Location(world,pos.x(),pos.y(),pos.z())))return InteractionResult.FAIL;
        var storage=context.getLevel().storageWorld();var entity=storage==null?null:storage.getBlockEntityAtIfLoaded(pos);
        var controller=entity==null?null:entity.controller.get(StoolController.class,controllerId);
        return controller!=null&&controller.sit(context.getPlayer())?InteractionResult.SUCCESS_AND_CANCEL:InteractionResult.PASS;
    }
}
