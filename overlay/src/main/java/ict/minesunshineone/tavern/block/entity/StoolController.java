package ict.minesunshineone.tavern.block.entity;

import ict.minesunshineone.tavern.item.StoolSeats;
import ict.minesunshineone.tavern.block.entity.render.StoolBody;
import net.momirealms.craftengine.bukkit.entity.seat.BukkitSeat;
import net.momirealms.craftengine.core.block.entity.*;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import net.momirealms.craftengine.core.block.entity.tick.BlockEntityTicker;
import net.momirealms.craftengine.core.block.entity.render.element.BlockEntityElement;
import net.momirealms.craftengine.core.entity.seat.*;
import net.momirealms.craftengine.core.entity.player.Player;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.util.Direction;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.core.world.CEWorld;
import net.momirealms.craftengine.core.world.WorldPosition;
import net.momirealms.craftengine.libraries.nbt.CompoundTag;
import org.bukkit.Bukkit;

/** World Liquor chairs need no ticker; base stools sample only their current passenger. */
public class StoolController extends BlockEntityController implements SeatOwner {
    private final StoolSeats seats;
    private final SeatConfig config;
    private BukkitSeat<StoolController> seat;
    private org.bukkit.entity.Entity nativeSeat;
    private final StoolBody body;
    private boolean loaded,removed,busy,occupied;
    private volatile boolean dirty=true;
    private long version=Long.MIN_VALUE;
    public StoolController(BlockEntity entity,StoolSeats seats,SeatConfig config,Key model){super(entity);this.seats=seats;this.config=config;seat=new BukkitSeat<>(this,config);body=model==null?null:new StoolBody(seats.plugin(),entity.pos,model);}
    private boolean valid(){return loaded&&!removed&&seats.active()&&!CraftEngine.instance().isReloading()&&blockEntity.world!=null&&blockEntity.isValid()
        &&Bukkit.isOwnedByCurrentRegion((org.bukkit.World)blockEntity.world.world().platformWorld(),blockEntity.pos.x()>>4,blockEntity.pos.z()>>4);}
    public boolean sit(Player player) {
        var actor=(org.bukkit.entity.Player)player.platformPlayer();
        if(busy||!valid()||!Bukkit.isOwnedByCurrentRegion(actor)||actor.getWorld()!=blockEntity.world.world().platformWorld())return false;
        if(nativeSeat!=null) {
            if(Bukkit.isOwnedByCurrentRegion(nativeSeat)&&nativeSeat.isValid()&&!nativeSeat.getPassengers().isEmpty())return false;
            destroyNativeSeat();
        }
        var existing=seat.getSeatEntity();
        if(existing!=null) {
            if(!Bukkit.isOwnedByCurrentRegion(existing)){var old=seat;seat=new BukkitSeat<>(this,config);seats.destroy(old);}
            else if(seat.isOccupied())return false;
        }
        var state=blockEntity.blockState;Direction facing=state.get(state.<Direction>getProperty("facing"));
        int yaw=switch(facing){case EAST->90;case SOUTH->180;case WEST->270;default->0;};
        busy=true;
        try {
            // World Liquor 1.1.8's ChairEntity sits at +0.9 and has zero height; the native player
            // attachment subtracts 0.6. The legacy default CE seat used the Tavern SitEntity offset.
            // Keep custom configured heights untouched; normalize only the shipped 0.3375 legacy default.
            var raw=state.owner().value().id();
            boolean worldChair=raw.asString().startsWith("kaleidoscope_world_liquor:bar_stool_");
            double anchor=blockEntity.pos.y()-(worldChair&&Float.compare(config.position().y,.3375f)==0?.0375:0.);
            boolean nativeChair=worldChair&&body==null&&config.position().x==0&&config.position().z==0
                    &&Float.compare(config.position().y,.3375f)==0&&Float.compare(config.yRot(),180)==0
                    &&!config.limitPlayerRotation()&&Float.isNaN(config.forcePlayerRotation());
            boolean nativeWet=this instanceof SofaController&&state.get(state.<Boolean>getProperty("waterlogged"))
                    &&config.position().x==0&&config.position().z==0&&Float.compare(config.position().y,-.05f)==0
                    &&!config.limitPlayerRotation()&&Float.isNaN(config.forcePlayerRotation());
            org.bukkit.entity.Entity entity;
            if(nativeChair) {
                nativeSeat=WorldLiquorChairSeat.mount(actor,blockEntity.pos.x()+.5,blockEntity.pos.y(),blockEntity.pos.z()+.5);
                entity=nativeSeat;
            } else if(nativeWet) {
                nativeSeat=WetSofaSeat.mount(actor,blockEntity.pos.x()+.5,blockEntity.pos.y(),blockEntity.pos.z()+.5,
                        org.bukkit.Location.normalizeYaw(yaw+config.yRot()),config.position().y);
                entity=nativeSeat;
            } else {
                boolean mounted=seat.spawnSeat(player,new WorldPosition(blockEntity.world.world(),blockEntity.pos.x()+.5,anchor,blockEntity.pos.z()+.5,0,worldChair?-180:yaw));
                if(!mounted)return false;
                entity=seat.getSeatEntity();
            }
            if(!valid()||blockEntity.blockState!=state||entity==null||!Bukkit.isOwnedByCurrentRegion(entity)
                    ||!Bukkit.isOwnedByCurrentRegion(actor)||!entity.isValid()||actor.getVehicle()!=entity||!seats.track(entity,()->dirty=true)) {
                if(nativeChair||nativeWet)destroyNativeSeat();else seats.destroy(seat);return false;
            }
            occupied=true;dirty=true;
        } finally {busy=false;}
        updateBody();return true;
    }
    @Override public <C extends BlockEntityController> BlockEntityTicker<C> createBlockEntityTicker(CEWorld world,ImmutableBlockState state){return body==null?null:createTickerHelper((BlockEntityTicker<StoolController>)(level,pos,block,value)->value.updateBody());}
    private void updateBody() {
        if(body==null||!dirty&&!occupied&&version==seats.version()||!valid()||busy)return;
        dirty=false;version=seats.version();
        Direction facing=blockEntity.blockState.get(blockEntity.blockState.<Direction>getProperty("facing"));float yaw=StoolBodyRules.facingYaw(facing);
        if(occupied) {
            var entity=seat.getSeatEntity();
            if(entity!=null&&Bukkit.isOwnedByCurrentRegion(entity)&&entity.isValid()) {
                var passengers=entity.getPassengers();
                if(!passengers.isEmpty()&&passengers.getFirst() instanceof org.bukkit.entity.LivingEntity actor&&Bukkit.isOwnedByCurrentRegion(actor)) {
                    float current=actor.getBodyYaw();if(Float.isFinite(current))yaw=current;
                } else occupied=false;
            } else {occupied=false;var old=seat;seat=new BukkitSeat<>(this,config);seats.destroy(old);}
        }
        body.update(yaw,version);
    }
    @Override public boolean hasElement(){return body!=null;}
    @Override public void gatherElements(java.util.function.Consumer<BlockEntityElement> consumer){if(body!=null)consumer.accept(body.display);}
    @Override public void preBlockStateChange(ImmutableBlockState state){dirty=true;}
    @Override public void saveSeatEntityData(CompoundTag data){data.putString("type","kaleidoscope_tavern:stool");}
    @Override public void onLoad(){loaded=true;dirty=true;if(body!=null){body.display.activate();updateBody();}}
    private void destroyNativeSeat(){
        var entity=nativeSeat;nativeSeat=null;if(entity!=null)seats.destroy(entity);
    }
    @Override public void onUnload(){loaded=false;occupied=false;destroyNativeSeat();seats.destroy(seat);if(body!=null)body.display.deactivate();}
    @Override public void onRemove(){removed=true;onUnload();}
}
