package ict.minesunshineone.worldliquor.compat;

import net.momirealms.craftengine.core.block.property.Properties;
import net.momirealms.craftengine.core.block.property.Property;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.libraries.nbt.ByteTag;
import net.momirealms.craftengine.libraries.nbt.StringTag;
import net.momirealms.craftengine.libraries.nbt.Tag;
import java.util.List;
import java.util.Optional;

/** Logical water flags without automatic CE waterlogging; preserves the legacy byte wire format. */
public final class FixedChairWaterProperty extends Property<String> {
    public static final String TYPE="kaleidoscope_world_liquor:legacy_chair_water";
    private static final String DRY="false", WET="true";
    private static final List<String> VALUES=List.of(DRY,WET);
    private static final ByteTag FALSE=new ByteTag((byte)0),TRUE=new ByteTag((byte)1);

    private FixedChairWaterProperty(String name,String fallback){
        super(name,String.class,fallback);
        setById(VALUES.toArray(String[]::new));
    }
    public static void register(){
        Properties.<String>register(Key.of(TYPE),(name,config)->{
            var fallback=config.getString("default",DRY);
            if(!name.equals("waterlogged")||!VALUES.contains(fallback))throw new IllegalArgumentException("Invalid fixed chair water property");
            return new FixedChairWaterProperty(name,fallback);
        });
    }
    @Override public int idFor(String value){return indexOf(value);}
    @Override public String valueName(String value){return value;}
    @Override public List<String> possibleValues(){return VALUES;}
    @Override public Optional<String> optional(String value){return Optional.ofNullable(valueByName(value));}
    @Override public Optional<Tag> createOptionalTag(String value){return optional(value).map(this::pack);}
    @Override public Tag pack(String value){return indexOf(value)==1?TRUE:FALSE;}
    @Override public String valueByName(String value){return DRY.equals(value)?DRY:WET.equals(value)?WET:null;}
    @Override public int indexOf(String value){return DRY.equals(value)?0:WET.equals(value)?1:-1;}
    @Override public String unpack(Tag tag){
        if(tag instanceof ByteTag old)return old.booleanValue()?WET:DRY;
        if(tag instanceof StringTag intermediate){
            var value=valueByName(intermediate.getAsString());
            if(value!=null)return value;
        }
        throw new IllegalArgumentException("Invalid serialized fixed chair water flag: "+tag);
    }
}
