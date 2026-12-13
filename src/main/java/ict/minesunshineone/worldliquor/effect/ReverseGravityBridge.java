package ict.minesunshineone.worldliquor.effect;

import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;

/** Server-loader bridge; inactive ticks short-circuit on a single volatile boolean read. */
public final class ReverseGravityBridge {
    public static final ConcurrentMap<UUID,BiFunction<Object,Object,Object>> handlers=new ConcurrentHashMap<>();
    public static final AtomicBoolean installed=new AtomicBoolean();
    public static volatile boolean active;
    private ReverseGravityBridge(){ }
    public static boolean run(UUID id,Object actor,String phase){if(!active||id==null)return false;BiFunction<Object,Object,Object> callback=handlers.get(id);return callback!=null&&Boolean.TRUE.equals(callback.apply(actor,phase));}
    public static double jump(UUID id,Object actor,double maximum){if(!active)return maximum;return run(id,actor,"jump")?-maximum:maximum;}
    public static double nativeY(double acceptedDeltaY,Object actor,UUID id){if(!active)return acceptedDeltaY;return run(id,actor,"floating_motion")?-acceptedDeltaY:acceptedDeltaY;}
    public static boolean unsupported(boolean nativeUnsupported,Object actor,UUID id){if(!active)return nativeUnsupported;return nativeUnsupported&&!run(id,actor,"ceiling_support");}
    public static Object eye(UUID id,Object actor,Object original){if(!active||id==null)return original;BiFunction<Object,Object,Object> callback=handlers.get(id);return callback==null?original:callback.apply(actor,original);}
}
