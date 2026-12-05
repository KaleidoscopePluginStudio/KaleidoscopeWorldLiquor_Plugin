package ict.minesunshineone.tavern.effect;

import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;

/** Server-loader bridge; inactive entities allocate nothing and do one UUID lookup. */
public final class ReverseGravityBridge {
    public static final ConcurrentMap<UUID,BiFunction<Object,Object,Object>> handlers=new ConcurrentHashMap<>();
    public static final AtomicBoolean installed=new AtomicBoolean();
    private ReverseGravityBridge(){ }
    public static boolean run(UUID id,Object actor,String phase){var callback=id==null?null:handlers.get(id);return callback!=null&&Boolean.TRUE.equals(callback.apply(actor,phase));}
    public static double jump(UUID id,Object actor,double maximum){return run(id,actor,"jump")?-maximum:maximum;}
    public static double nativeY(double acceptedDeltaY,Object actor,UUID id){return run(id,actor,"floating_motion")?-acceptedDeltaY:acceptedDeltaY;}
    public static boolean unsupported(boolean nativeUnsupported,Object actor,UUID id){return nativeUnsupported&&!run(id,actor,"ceiling_support");}
    public static Object eye(UUID id,Object actor,Object original){var callback=id==null?null:handlers.get(id);return callback==null?original:callback.apply(actor,original);}
}
