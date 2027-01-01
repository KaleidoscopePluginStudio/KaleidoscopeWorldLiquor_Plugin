package ict.minesunshineone.worldliquor.compat;

import net.kaleidoscope.lib.plugin.ContentInstaller;
import net.kaleidoscope.lib.util.AtomicFiles;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.ScalarNode;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import static ict.minesunshineone.worldliquor.compat.YamlNodes.*;

/** Upgrade the property and stock placer together; keep all serialized states, models, and local tuning. */
public final class FixedChairMigration {
    private FixedChairMigration() { }
    public static int apply(Path pack) throws IOException {
        var target=pack.resolve("configuration/world_liquor/stools.yml");
        if(!Files.exists(target))return 0;
        var file=target.toRealPath();
        var packRoot=pack.toRealPath();
        if(!file.startsWith(packRoot))throw new IOException("Fixed chair configuration points outside the pack");
        var before=Files.readAllBytes(file);
        var yaml=yaml();
        var root=load(yaml,new String(before,StandardCharsets.UTF_8));
        if(!(child(root,"blocks") instanceof MappingNode blocks))return 0;
        int changed=0;
        var items = child(root, "items");
        for(var entry:blocks.getValue()){
            if(!(entry.getKeyNode() instanceof ScalarNode id)||!id.getValue().startsWith("kaleidoscope_world_liquor:bar_stool_"))continue;
            var definition=entry.getValueNode();
            if(!(child(child(definition,"states"),"properties") instanceof MappingNode properties) ||
                !(child(properties,"waterlogged") instanceof MappingNode old) || !(child(old,"type") instanceof ScalarNode type))
                throw new IOException("Missing fixed chair state schema: "+id.getValue());
            // Only rewrite the original self-targeting block item. Preserve third-party placers.
            boolean upgradedItem = false;
            if (child(child(items, id.getValue()), "behavior") instanceof MappingNode placer
                    && child(placer, "type") instanceof ScalarNode kind && kind.getValue().equals("block_item")
                    && child(placer, "block") instanceof ScalarNode targetId && id.getValue().equals(targetId.getValue())) {
                put(placer, "type", yaml.represent(FixedChairWaterProperty.ITEM_TYPE));
                upgradedItem = true;
            }
            if (type.getValue().equals(FixedChairWaterProperty.TYPE)) {
                if (upgradedItem) changed++;
                continue;
            }
            if(!java.util.Set.of("boolean","string").contains(type.getValue()) ||
                    !(child(old,"default") instanceof ScalarNode fallback)||
                    !java.util.Set.of("true","false").contains(fallback.getValue()))
                throw new IOException("Unexpected old chair schema: "+id.getValue());
            var intermediate=type.getValue().equals("string");
            if(!intermediate&&old.getValue().size()!=2||intermediate&&(old.getValue().size()!=3||
                    !(child(old,"values") instanceof org.yaml.snakeyaml.nodes.SequenceNode values)||values.getValue().size()!=2||
                    !(values.getValue().get(0) instanceof ScalarNode first)||!(values.getValue().get(1) instanceof ScalarNode second)||
                    !first.getValue().equals("false")||!second.getValue().equals("true")))
                throw new IOException("Unexpected old chair property options: "+id.getValue());
            put(properties,"waterlogged",load(yaml,"type: "+FixedChairWaterProperty.TYPE+"\ndefault: \""+fallback.getValue()+"\"\n"));
            changed++;
        }
        if(changed==0)return 0;
        var output=new StringWriter(); yaml.serialize(root,output);
        save(packRoot,file,before,output.toString());
        return changed;
    }
    private static void save(Path packRoot,Path file,byte[] before,String result)throws IOException {
        String fingerprint;
        try{fingerprint=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(before)).substring(0,16);}
        catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
        var backup=file.resolveSibling(file.getFileName()+".pre-fixed-chair-"+fingerprint+".bak");
        if(Files.exists(backup)){
            if(!Arrays.equals(Files.readAllBytes(backup),before))throw new IOException("Conflicting chair schema backup");
        }else Files.write(backup,before,StandardOpenOption.CREATE_NEW);
        byte[] after=result.getBytes(StandardCharsets.UTF_8);
        var temp=Files.createTempFile(file.getParent(),"fixed-chair-",".tmp");
        try{
            Files.write(temp,after);
            if(!Arrays.equals(Files.readAllBytes(file),before))throw new IOException("Chair configuration changed during migration");
            AtomicFiles.moveReplace(temp,file);
        }finally{Files.deleteIfExists(temp);}
        ContentInstaller.recordMigration(packRoot,file,before,after);
    }
}
