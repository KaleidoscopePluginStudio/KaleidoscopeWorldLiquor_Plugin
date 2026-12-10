package ict.minesunshineone.tavern.effect;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.momirealms.craftengine.libraries.bytebuddy.ByteBuddy;
import net.momirealms.craftengine.libraries.bytebuddy.agent.ByteBuddyAgent;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.*;
import net.momirealms.craftengine.libraries.bytebuddy.asm.*;
import net.momirealms.craftengine.libraries.bytebuddy.description.type.TypeDescription;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.*;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.momirealms.craftengine.libraries.bytebuddy.implementation.bytecode.assign.Assigner;
import net.momirealms.craftengine.libraries.bytebuddy.jar.asm.*;
import net.momirealms.craftengine.libraries.bytebuddy.pool.TypePool;
import net.momirealms.craftengine.libraries.bytebuddy.utility.JavaModule;
import java.lang.instrument.Instrumentation;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.BiFunction;
import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.*;

public final class NativeReverseGravity implements AutoCloseable {
    static final String ENTITY="net.minecraft.world.entity.Entity",LIVING="net.minecraft.world.entity.LivingEntity",BRIDGE="ict.minesunshineone.tavern.effect.ReverseGravityBridge";
    static final String CONNECTION="net.minecraft.server.network.ServerGamePacketListenerImpl";
    private static final String PLAYER="net/minecraft/server/level/ServerPlayer";
    private final ConcurrentMap<UUID,BiFunction<Object,Object,Object>> handlers;
    private final BiFunction<Object,Object,Object> handler;
    private final AtomicBoolean installed;
    private final Instrumentation instrumentation;
    private final ResettableClassFileTransformer transformer;
    private volatile boolean closed;
    @SuppressWarnings("unchecked") NativeReverseGravity(ClassLoader pluginLoader,BiFunction<Object,Object,Object> handler) {
        this.handler=handler;
        try {
            // Only non-public ByteBuddy/ASM hook targets need runtime reflection checks; public NMS members are verified at compile time.
            if (Entity.class.getDeclaredField("uuid").getType() != UUID.class
                    || LivingEntity.class.getDeclaredMethod("calculateFallDamage", double.class, float.class).getReturnType() != int.class) {
                throw new IllegalStateException("Reverse gravity native signatures changed");
            }
            if (ServerGamePacketListenerImpl.class.getDeclaredMethod("handlePlayerPositionChange",
                    double.class, double.class, double.class, float.class, float.class, boolean.class, boolean.class).getReturnType() != void.class) {
                throw new IllegalStateException("Reverse gravity movement classification signature changed");
            }
            ClassLoader serverLoader = Entity.class.getClassLoader();
            Class<?> bridge;
            try {
                bridge = Class.forName(BRIDGE, false, serverLoader);
            } catch (ClassNotFoundException absent) {
                var locator = ict.minesunshineone.kaleidoscope.util.BridgeBytecode.locator(pluginLoader);
                bridge = new ByteBuddy().redefine(TypePool.Default.of(locator).describe(BRIDGE).resolve(), locator)
                        .make().load(serverLoader, ClassLoadingStrategy.Default.INJECTION).getLoaded();
            }
            handlers = (ConcurrentMap<UUID, BiFunction<Object, Object, Object>>) bridge.getField("handlers").get(null);
            installed = (AtomicBoolean) bridge.getField("installed").get(null);
            if (!handlers.isEmpty()) {
                throw new IllegalStateException("Reverse gravity callbacks are already active");
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot bind reverse gravity", error);
        }
        Instrumentation agent;try{agent=ByteBuddyAgent.getInstrumentation();}catch(IllegalStateException absent){agent=ByteBuddyAgent.install();}instrumentation=agent;
        if(!installed.compareAndSet(false,true))throw new IllegalStateException("Reverse gravity transformer is already installed");
        var failure=new AtomicReference<Throwable>();Set<String> applied=ConcurrentHashMap.newKeySet();
        transformer=new AgentBuilder.Default().disableClassFormatChanges().with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
            .with(new AgentBuilder.Listener.Adapter(){
                @Override public void onError(String name,ClassLoader loader,JavaModule module,boolean loaded,Throwable error){if(name.equals(ENTITY)||name.equals(LIVING)||name.equals(CONNECTION))failure.compareAndSet(null,error);}
                @Override public void onTransformation(TypeDescription type,ClassLoader loader,JavaModule module,boolean loaded,DynamicType dynamic){applied.add(type.getName());}
            }).type(named(ENTITY).or(named(LIVING)).or(named(CONNECTION))).transform((builder,type,loader,module,domain)->visitor(builder,type.getName())).installOn(instrumentation);
        if(failure.get()!=null||!applied.equals(Set.of(ENTITY,LIVING,CONNECTION))){if(transformer.reset(instrumentation,AgentBuilder.RedefinitionStrategy.RETRANSFORMATION))installed.set(false);throw new IllegalStateException("Reverse gravity transformer did not bind the native classes",failure.get());}
    }
    static DynamicType.Builder<?> visitor(DynamicType.Builder<?> builder,String target) {
        if(target.equals(ENTITY))return builder.visit(Advice.to(EyeAdvice.class).on(named("getEyePosition").and(takesArguments(float.class))));
        if(target.equals(CONNECTION))return floatingClassifier(builder);
        return builder.visit(Advice.to(TickAdvice.class).on(named("tick").and(takesArguments(0))))
            .visit(Advice.to(TravelAdvice.class).on(named("travel").and(takesArguments(1)).and(takesArgument(0,named("net.minecraft.world.phys.Vec3")))))
            .visit(Advice.to(FallAdvice.class).on(named("calculateFallDamage").and(takesArguments(double.class,float.class))))
            .visit(new AsmVisitorWrapper.ForDeclaredMethods().method(named("jumpFromGround").and(takesArguments(0)),(type,method,visitor,context,pool,writer,reader)->new MethodVisitor(Opcodes.ASM9,visitor) {
                private int calls;
                @Override public void visitMethodInsn(int opcode,String owner,String name,String descriptor,boolean itf) {
                    super.visitMethodInsn(opcode,owner,name,descriptor,itf);
                    if(opcode==Opcodes.INVOKESTATIC&&owner.equals("java/lang/Math")&&name.equals("max")&&descriptor.equals("(DD)D")) {
                        calls++;
                        // Leave native jump checks, sprint impulse limits and synchronization flags in place.
                        super.visitVarInsn(Opcodes.ALOAD,0);super.visitFieldInsn(Opcodes.GETFIELD,ENTITY.replace('.','/'),"uuid","Ljava/util/UUID;");
                        super.visitInsn(Opcodes.DUP_X2);super.visitInsn(Opcodes.POP);super.visitVarInsn(Opcodes.ALOAD,0);super.visitInsn(Opcodes.DUP_X2);super.visitInsn(Opcodes.POP);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC,BRIDGE.replace('.','/'),"jump","(Ljava/util/UUID;Ljava/lang/Object;D)D",false);
                    }
                }
                @Override public void visitEnd(){if(calls!=1)throw new IllegalStateException("Native jump maximum changed: "+calls);super.visitEnd();}
            }).writerFlags(ClassWriter.COMPUTE_MAXS));
    }
    // The server's movement validator already checked position and speed at this point. Keep its
    // floating threshold, duration and vehicle logic; only interpret player vertical direction/support
    // in the reference frame of the verified, active reverse-gravity effect.
    private static DynamicType.Builder<?> floatingClassifier(DynamicType.Builder<?> builder) {
        final String owner=CONNECTION.replace('.','/'), bridge=BRIDGE.replace('.','/');
        return builder.visit(new AsmVisitorWrapper.ForDeclaredMethods().method(named("handlePlayerPositionChange")
            .and(takesArguments(double.class,double.class,double.class,float.class,float.class,boolean.class,boolean.class)),
            (type,method,visitor,context,pool,writer,reader)->new MethodVisitor(Opcodes.ASM9,visitor) {
                private int thresholds, support;
                @Override public void visitLdcInsn(Object value) {
                    if(Double.valueOf(-.03125D).equals(value)){
                        thresholds++;actorAndId();
                        super.visitMethodInsn(Opcodes.INVOKESTATIC,bridge,"nativeY","(DLjava/lang/Object;Ljava/util/UUID;)D",false);
                    }
                    super.visitLdcInsn(value);
                }
                @Override public void visitMethodInsn(int op,String callOwner,String name,String descriptor,boolean itf) {
                    super.visitMethodInsn(op,callOwner,name,descriptor,itf);
                    if(op==Opcodes.INVOKEVIRTUAL&&callOwner.equals(owner)&&name.equals("noBlocksAround")&&descriptor.equals("(Lnet/minecraft/world/entity/Entity;)Z")) {
                        support++;actorAndId();
                        super.visitMethodInsn(Opcodes.INVOKESTATIC,bridge,"unsupported","(ZLjava/lang/Object;Ljava/util/UUID;)Z",false);
                    }
                }
                private void actorAndId() {
                    super.visitVarInsn(Opcodes.ALOAD,0);
                    super.visitFieldInsn(Opcodes.GETFIELD,owner,"player","L"+PLAYER+";");
                    super.visitInsn(Opcodes.DUP);
                    super.visitMethodInsn(Opcodes.INVOKEVIRTUAL,PLAYER,"getUUID","()Ljava/util/UUID;",false);
                }
                @Override public void visitEnd(){
                    if(thresholds!=1||support!=1)throw new IllegalStateException("Native floating classifier changed: "+thresholds+", "+support);
                    super.visitEnd();
                }
            }).writerFlags(ClassWriter.COMPUTE_MAXS));
    }
    public static final class TickAdvice {
        @Advice.OnMethodEnter public static void enter(@Advice.This Object actor,@Advice.FieldValue("uuid") UUID id){ReverseGravityBridge.run(id,actor,"head");}
        @Advice.OnMethodExit public static void exit(@Advice.This Object actor,@Advice.FieldValue("uuid") UUID id){ReverseGravityBridge.run(id,actor,"tail");}
    }
    public static final class TravelAdvice {
        @Advice.OnMethodExit public static void exit(@Advice.This Object actor,@Advice.FieldValue("uuid") UUID id){ReverseGravityBridge.run(id,actor,"travel");}
    }
    public static final class FallAdvice {
        @Advice.OnMethodEnter(skipOn=Advice.OnNonDefaultValue.class) public static boolean enter(@Advice.This Object actor,@Advice.FieldValue("uuid") UUID id){return ReverseGravityBridge.run(id,actor,"fall");}
        @Advice.OnMethodExit public static void exit(@Advice.Enter boolean active,@Advice.Return(readOnly=false) int damage){if(active)damage=0;}
    }
    public static final class EyeAdvice {
        @Advice.OnMethodExit public static void exit(@Advice.This Object actor,@Advice.FieldValue("uuid") UUID id,@Advice.Return(readOnly=false,typing=Assigner.Typing.DYNAMIC) Object eye){eye=ReverseGravityBridge.eye(id,actor,eye);}
    }
    void active(UUID id,boolean value){if(value&&!closed){handlers.put(id,handler);if(closed)handlers.remove(id,handler);}else handlers.remove(id,handler);}
    void disableAll(){handlers.entrySet().removeIf(entry->entry.getValue()==handler);}
    boolean ready(){return !closed;}
    @Override public void close(){if(closed)return;closed=true;disableAll();if(!transformer.reset(instrumentation,AgentBuilder.RedefinitionStrategy.RETRANSFORMATION))throw new IllegalStateException("Cannot restore reverse gravity native hooks");installed.set(false);}
}
