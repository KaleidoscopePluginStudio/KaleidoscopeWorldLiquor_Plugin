package ict.minesunshineone.tavern.effect.compat;

import ict.minesunshineone.tavern.effect.RespawnPoint;
import ict.minesunshineone.tavern.effect.ReverseGravityBridge;
import ict.minesunshineone.tavern.effect.ReverseGravityHandle;
import ict.minesunshineone.tavern.effect.WaterWalkRules;
import ict.minesunshineone.tavern.effect.WorldLiquorEffectBridge;
import ict.minesunshineone.tavern.effect.WorldLiquorRules;
import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import net.kaleidoscope.lib.compat.EntityClassResolver;
import net.kaleidoscope.lib.compat.NativeHookInstaller;
import net.kaleidoscope.lib.hook.BridgeBytecode;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.util.LocationUtils;
import net.momirealms.craftengine.core.world.BlockPos;
import net.momirealms.craftengine.libraries.bytebuddy.ByteBuddy;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.AgentBuilder;
import net.momirealms.craftengine.libraries.bytebuddy.agent.builder.ResettableClassFileTransformer;
import net.momirealms.craftengine.libraries.bytebuddy.asm.Advice;
import net.momirealms.craftengine.libraries.bytebuddy.asm.AsmVisitorWrapper;
import net.momirealms.craftengine.libraries.bytebuddy.description.type.TypeDescription;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.ClassFileLocator;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.DynamicType;
import net.momirealms.craftengine.libraries.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.momirealms.craftengine.libraries.bytebuddy.implementation.bytecode.assign.Assigner;
import net.momirealms.craftengine.libraries.bytebuddy.jar.asm.ClassReader;
import net.momirealms.craftengine.libraries.bytebuddy.jar.asm.ClassVisitor;
import net.momirealms.craftengine.libraries.bytebuddy.jar.asm.ClassWriter;
import net.momirealms.craftengine.libraries.bytebuddy.jar.asm.MethodVisitor;
import net.momirealms.craftengine.libraries.bytebuddy.jar.asm.Opcodes;
import net.momirealms.craftengine.libraries.bytebuddy.pool.TypePool;
import net.momirealms.craftengine.libraries.bytebuddy.utility.JavaModule;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.CraftWorldProxy;
import net.momirealms.craftengine.proxy.bukkit.craftbukkit.entity.CraftEntityProxy;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.named;
import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.takesArgument;
import static net.momirealms.craftengine.libraries.bytebuddy.matcher.ElementMatchers.takesArguments;

/**
 * Multi-version (1.21.1-26.3) NMS/Paper/ByteBuddy bridge for World Liquor effects and cooldowns.
 * Zero static links to 1.21.5+/26.x-only RespawnConfig, RespawnData, vehicle.minecart.*, or Input.
 */
public final class WorldLiquorEffectCompat implements WorldLiquorEffectBridge {
    private static final String ENTITY = "net.minecraft.world.entity.Entity";
    private static final String LIVING = "net.minecraft.world.entity.LivingEntity";
    private static final String CONNECTION = "net.minecraft.server.network.ServerGamePacketListenerImpl";
    private static final String BRIDGE = "ict.minesunshineone.tavern.effect.ReverseGravityBridge";
    private static final String PLAYER_INTERNAL = "net/minecraft/server/level/ServerPlayer";

    private static final Field SHARED_FLAGS_FIELD = declaredField(net.minecraft.world.entity.Entity.class, "DATA_SHARED_FLAGS_ID");
    private static final MethodHandle BRUSH_LOOT_GETTER = brushLootGetter();
    private static final Class<?> MINECART_CONTAINER = EntityClassResolver.resolve(
            "net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer",
            "net.minecraft.world.entity.vehicle.AbstractMinecartContainer");
    private static final MethodHandle MINECART_LOOT = firstPublicMethod(MINECART_CONTAINER, "getContainerLootTable", "getLootTable");
    // Level.explode returns Explosion on MC 1.21.1 and void on MC 1.21.2+; adapt return type to void.
    private static final MethodHandle LEVEL_EXPLODE = resolveExplode();

    private static final class RespawnAccess {
        static final Method GET_RESPAWN_CONFIG = optionalMethod(ServerPlayer.class, "getRespawnConfig");
        static final Method CFG_RESPAWN_DATA = GET_RESPAWN_CONFIG == null ? null : optionalMethod(GET_RESPAWN_CONFIG.getReturnType(), "respawnData");
        static final Method DATA_DIMENSION = CFG_RESPAWN_DATA != null
                ? optionalMethod(CFG_RESPAWN_DATA.getReturnType(), "dimension")
                : (GET_RESPAWN_CONFIG != null ? optionalMethod(GET_RESPAWN_CONFIG.getReturnType(), "dimension") : null);
        static final Method DATA_POS = CFG_RESPAWN_DATA != null
                ? optionalMethod(CFG_RESPAWN_DATA.getReturnType(), "pos")
                : (GET_RESPAWN_CONFIG != null ? optionalMethod(GET_RESPAWN_CONFIG.getReturnType(), "pos") : null);
        static final Method LEVEL_RESPAWN_DATA = optionalMethod(ServerLevel.class, "getRespawnData");
        static final Method LEVEL_SHARED_SPAWN_POS = optionalMethod(ServerLevel.class, "getSharedSpawnPos");
        static final Method LEGACY_DIMENSION = optionalMethod(ServerPlayer.class, "getRespawnDimension");
        static final Method LEGACY_POS = optionalMethod(ServerPlayer.class, "getRespawnPosition");
    }

    private static final class InputAccess {
        static final MethodHandle GET_CURRENT_INPUT;
        static final MethodHandle IS_JUMP;
        static final MethodHandle IS_FORWARD;

        static {
            MethodHandle current = null;
            MethodHandle jump = null;
            MethodHandle forward = null;
            try {
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                Method getInput = Player.class.getMethod("getCurrentInput");
                Class<?> inputClass = getInput.getReturnType();
                current = lookup.unreflect(getInput);
                jump = lookup.unreflect(inputClass.getMethod("isJump"));
                forward = lookup.unreflect(inputClass.getMethod("isForward"));
            } catch (ReflectiveOperationException legacy1211) {
                current = null;
            }
            GET_CURRENT_INPUT = current;
            IS_JUMP = jump;
            IS_FORWARD = forward;
        }
    }

    private static final class CooldownAccess {
        static final MethodHandle HAS_ITEM;
        static final MethodHandle GET_ITEM;
        static final MethodHandle SET_ITEM;

        static {
            MethodHandle has = null;
            MethodHandle get = null;
            MethodHandle set = null;
            try {
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                has = lookup.unreflect(HumanEntity.class.getMethod("hasCooldown", ItemStack.class));
                get = lookup.unreflect(HumanEntity.class.getMethod("getCooldown", ItemStack.class));
                set = lookup.unreflect(HumanEntity.class.getMethod("setCooldown", ItemStack.class, int.class));
            } catch (ReflectiveOperationException legacy1211) {
                has = null;
            }
            HAS_ITEM = has;
            GET_ITEM = get;
            SET_ITEM = set;
        }
    }

    public WorldLiquorEffectCompat() { }

    @Override
    public void explodeTnt(LivingEntity entity, double x, double y, double z, float power) {
        Level level = (Level) CraftWorldProxy.INSTANCE.getWorld(entity.getWorld());
        net.minecraft.world.entity.Entity actor = (net.minecraft.world.entity.Entity) CraftEntityProxy.INSTANCE.getEntity(entity);
        try {
            LEVEL_EXPLODE.invokeExact(level, actor, x, y, z, power, false, Level.ExplosionInteraction.TNT);
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot execute World Liquor TNT-mode explosion", error);
        }
    }

    @Override
    public void playerCrit(Player player, LivingEntity target) {
        ((net.minecraft.world.entity.player.Player) CraftEntityProxy.INSTANCE.getEntity(player))
                .crit((net.minecraft.world.entity.Entity) CraftEntityProxy.INSTANCE.getEntity(target));
    }

    @Override
    public void sendCritParticles(World world, double x, double y, double z) {
        ServerLevel level = (ServerLevel) CraftWorldProxy.INSTANCE.getWorld(world);
        level.sendParticles(ParticleTypes.CRIT, x, y, z, 0, 0d, -0.1d, 0d, 1d);
    }

    @Override
    @SuppressWarnings("unchecked")
    public RespawnPoint respawnTarget(Player player) {
        MinecraftServer server = MinecraftServer.getServer();
        ServerPlayer nativePlayer = (ServerPlayer) CraftEntityProxy.INSTANCE.getEntity(player);
        try {
            if (RespawnAccess.GET_RESPAWN_CONFIG != null) {
                Object cfg = RespawnAccess.GET_RESPAWN_CONFIG.invoke(nativePlayer);
                Object data = (cfg == null || RespawnAccess.CFG_RESPAWN_DATA == null)
                        ? cfg
                        : RespawnAccess.CFG_RESPAWN_DATA.invoke(cfg);
                ServerLevel level = data == null
                        ? server.overworld()
                        : server.getLevel((ResourceKey<Level>) RespawnAccess.DATA_DIMENSION.invoke(data));
                if (level == null) {
                    return null;
                }
                net.minecraft.core.BlockPos pos;
                if (data != null) {
                    pos = (net.minecraft.core.BlockPos) RespawnAccess.DATA_POS.invoke(data);
                } else if (RespawnAccess.LEVEL_RESPAWN_DATA != null && RespawnAccess.DATA_POS != null) {
                    pos = (net.minecraft.core.BlockPos) RespawnAccess.DATA_POS.invoke(RespawnAccess.LEVEL_RESPAWN_DATA.invoke(level));
                } else {
                    pos = (net.minecraft.core.BlockPos) RespawnAccess.LEVEL_SHARED_SPAWN_POS.invoke(level);
                }
                return new RespawnPoint(level.getWorld(), pos.getX(), pos.getY(), pos.getZ());
            }
            // MC 1.21.1-1.21.4 fallback: ServerPlayer.getRespawnDimension / getRespawnPosition
            ResourceKey<Level> dimension = RespawnAccess.LEGACY_DIMENSION != null
                    ? (ResourceKey<Level>) RespawnAccess.LEGACY_DIMENSION.invoke(nativePlayer)
                    : null;
            net.minecraft.core.BlockPos respawnPos = RespawnAccess.LEGACY_POS != null
                    ? (net.minecraft.core.BlockPos) RespawnAccess.LEGACY_POS.invoke(nativePlayer)
                    : null;
            ServerLevel level = dimension == null ? server.overworld() : server.getLevel(dimension);
            if (level == null) {
                return null;
            }
            net.minecraft.core.BlockPos pos = respawnPos != null
                    ? respawnPos
                    : (net.minecraft.core.BlockPos) RespawnAccess.LEVEL_SHARED_SPAWN_POS.invoke(level);
            return new RespawnPoint(level.getWorld(), pos.getX(), pos.getY(), pos.getZ());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot read raw player respawn point", error);
        }
    }

    @Override
    public boolean isRespawnPositionSafe(World world, int x, int y, int z) {
        ServerLevel level = (ServerLevel) CraftWorldProxy.INSTANCE.getWorld(world);
        net.minecraft.core.BlockPos feet = new net.minecraft.core.BlockPos(x, y, z);
        net.minecraft.core.BlockPos head = new net.minecraft.core.BlockPos(x, y + 1, z);
        net.minecraft.core.BlockPos floor = new net.minecraft.core.BlockPos(x, y - 1, z);
        if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                || !level.getBlockState(head).getCollisionShape(level, head).isEmpty()) {
            return false;
        }
        BlockState below = level.getBlockState(floor);
        return below.isSolid() || below.liquid();
    }

    @Override
    public Object adjustWaterWalk(Object nativeActor, Object original, LivingEntity entity) {
        if (!(nativeActor instanceof net.minecraft.world.entity.LivingEntity actor) || !(original instanceof Vec3 movement)) {
            return original;
        }
        double oldY = movement.y;
        if (!Double.isFinite(oldY) || oldY > 0 || actor.isShiftKeyDown()) {
            return original;
        }
        var location = entity.getLocation();
        var world = entity.getWorld();
        var box = entity.getBoundingBox();
        var bounds = new WaterWalkRules.Bounds(
                box.getMinX() - .5, box.getMinY() - .5, box.getMinZ() - .5,
                box.getMaxX() + .5, box.getMaxY() + .5, box.getMaxZ() + .5);
        Level level = actor.level();
        double nextY = oldY;
        for (var offset : WaterWalkRules.OFFSETS) {
            int x = location.getBlockX() + offset.x();
            int y = location.getBlockY() + offset.y();
            int z = location.getBlockZ() + offset.z();
            if (y < world.getMinHeight() || y >= world.getMaxHeight()
                    || !world.isChunkLoaded(x >> 4, z >> 4)
                    || !Bukkit.isOwnedByCurrentRegion(world, x >> 4, z >> 4)) {
                continue;
            }
            var fluid = level.getFluidState(new net.minecraft.core.BlockPos(x, y, z));
            if (fluid.isEmpty() || !fluid.is(FluidTags.WATER)) {
                continue;
            }
            double ownHeight = fluid.getOwnHeight();
            if (WaterWalkRules.intersects(bounds, x, y, z, ownHeight)) {
                nextY = WaterWalkRules.raise(nextY, location.getY(), y, ownHeight);
            }
        }
        if (nextY <= oldY) {
            return original;
        }
        actor.setOnGround(true);
        actor.resetFallDistance();
        return new Vec3(movement.x, nextY, movement.z);
    }

    @Override
    public Object reverseGravityEye(Object original, double offset) {
        Vec3 eye = (Vec3) original;
        return Double.isFinite(eye.y) && Double.isFinite(offset) ? new Vec3(eye.x, eye.y + offset, eye.z) : original;
    }

    @Override
    public double[] entityDeltaMovement(Object actor) {
        Vec3 motion = ((net.minecraft.world.entity.Entity) actor).getDeltaMovement();
        return new double[]{motion.x, motion.y, motion.z};
    }

    @Override
    public void setEntityOnGround(Object actor, boolean onGround) {
        ((net.minecraft.world.entity.Entity) actor).setOnGround(onGround);
    }

    @Override
    public boolean worldHasCollision(World world, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        AABB shifted = new AABB(minX, minY, minZ, maxX, maxY, maxZ);
        CollisionGetter level = (CollisionGetter) BukkitAdaptor.adapt(world).minecraftWorld();
        return !level.noCollision(shifted);
    }

    @Override
    @SuppressWarnings("unchecked")
    public ReverseGravityHandle installReverseGravity(ClassLoader pluginLoader, BiFunction<Object, Object, Object> handler) {
        Class<?> fallDistanceType;
        boolean usePositionChangeMethod;
        ConcurrentMap<UUID, BiFunction<Object, Object, Object>> handlers;
        AtomicBoolean installed;
        Field activeField;
        try {
            if (net.minecraft.world.entity.Entity.class.getDeclaredField("uuid").getType() != UUID.class) {
                throw new IllegalStateException("Reverse gravity Entity.uuid field changed");
            }
            Method fallDouble = optionalDeclaredMethod(net.minecraft.world.entity.LivingEntity.class, "calculateFallDamage", double.class, float.class);
            Method fallFloat = fallDouble != null ? null : optionalDeclaredMethod(net.minecraft.world.entity.LivingEntity.class, "calculateFallDamage", float.class, float.class);
            Method fallMethod = fallDouble != null ? fallDouble : fallFloat;
            if (fallMethod == null || fallMethod.getReturnType() != int.class) {
                throw new IllegalStateException("Reverse gravity calculateFallDamage signature changed");
            }
            fallDistanceType = fallDouble != null ? double.class : float.class;

            Method posChange = optionalDeclaredMethod(ServerGamePacketListenerImpl.class, "handlePlayerPositionChange",
                    double.class, double.class, double.class, float.class, float.class, boolean.class, boolean.class);
            if (posChange != null && posChange.getReturnType() == void.class) {
                usePositionChangeMethod = true;
            } else {
                Class<?> movePacket = Class.forName("net.minecraft.network.protocol.game.ServerboundMovePlayerPacket");
                Method movePlayer = optionalDeclaredMethod(ServerGamePacketListenerImpl.class, "handleMovePlayer", movePacket);
                if (movePlayer == null || movePlayer.getReturnType() != void.class) {
                    throw new IllegalStateException("Reverse gravity movement classification signature changed");
                }
                usePositionChangeMethod = false;
            }

            ClassLoader serverLoader = net.minecraft.world.entity.Entity.class.getClassLoader();
            Class<?> bridge;
            try {
                bridge = Class.forName(BRIDGE, false, serverLoader);
            } catch (ClassNotFoundException absent) {
                var locator = BridgeBytecode.locator(pluginLoader);
                bridge = new ByteBuddy()
                        .redefine(TypePool.Default.of(locator).describe(BRIDGE).resolve(), locator)
                        .make()
                        .load(serverLoader, ClassLoadingStrategy.Default.INJECTION)
                        .getLoaded();
            }
            handlers = (ConcurrentMap<UUID, BiFunction<Object, Object, Object>>) bridge.getField("handlers").get(null);
            installed = (AtomicBoolean) bridge.getField("installed").get(null);
            activeField = bridge.getField("active");
            if (!handlers.isEmpty()) {
                throw new IllegalStateException("Reverse gravity callbacks are already active");
            }
            setBridgeActive(activeField, false);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot bind reverse gravity", error);
        }

        Instrumentation instrumentation = NativeHookInstaller.instrumentation();
        if (!installed.compareAndSet(false, true)) {
            throw new IllegalStateException("Reverse gravity transformer is already installed");
        }
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Set<String> applied = ConcurrentHashMap.newKeySet();
        Class<?> fallArg0 = fallDistanceType;
        boolean hookPosChange = usePositionChangeMethod;
        boolean jumpUsesMathMax = jumpFromGroundUsesMathMax();
        ResettableClassFileTransformer transformer = new AgentBuilder.Default()
                .disableClassFormatChanges()
                .with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
                .with(new AgentBuilder.Listener.Adapter() {
                    @Override
                    public void onError(String name, ClassLoader loader, JavaModule module, boolean loaded, Throwable error) {
                        if (name.equals(ENTITY) || name.equals(LIVING) || name.equals(CONNECTION)) {
                            failure.compareAndSet(null, error);
                        }
                    }

                    @Override
                    public void onTransformation(TypeDescription type, ClassLoader loader, JavaModule module,
                                                 boolean loaded, DynamicType dynamic) {
                        applied.add(type.getName());
                    }
                })
                .type(named(ENTITY).or(named(LIVING)).or(named(CONNECTION)))
                .transform((builder, type, loader, module, domain) -> visitor(builder, type.getName(), fallArg0, hookPosChange, jumpUsesMathMax))
                .installOn(instrumentation);
        if (failure.get() != null || !applied.equals(Set.of(ENTITY, LIVING, CONNECTION))) {
            if (transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)) {
                installed.set(false);
            }
            throw new IllegalStateException("Reverse gravity transformer did not bind the native classes", failure.get());
        }
        return new ReverseGravityHandle() {
            private volatile boolean closed;

            @Override
            public void active(UUID id, boolean value) {
                synchronized (handlers) {
                    if (value && !this.closed) {
                        handlers.put(id, handler);
                        if (this.closed) {
                            handlers.remove(id, handler);
                        }
                    } else {
                        handlers.remove(id, handler);
                    }
                    setBridgeActive(activeField, !handlers.isEmpty());
                }
            }

            @Override
            public void disableAll() {
                synchronized (handlers) {
                    handlers.entrySet().removeIf(entry -> entry.getValue() == handler);
                    setBridgeActive(activeField, !handlers.isEmpty());
                }
            }

            @Override
            public boolean ready() {
                return !this.closed;
            }

            @Override
            public void close() {
                if (this.closed) {
                    return;
                }
                this.closed = true;
                disableAll();
                if (!transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)) {
                    throw new IllegalStateException("Cannot restore reverse gravity native hooks");
                }
                installed.set(false);
            }
        };
    }

    private static boolean jumpFromGroundUsesMathMax() {
        boolean[] found = new boolean[1];
        byte[] bytecode = ClassFileLocator.ForClassLoader.read(net.minecraft.world.entity.LivingEntity.class);
        new ClassReader(bytecode).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                if (!"jumpFromGround".equals(name) || !"()V".equals(descriptor)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String callName, String callDesc, boolean itf) {
                        if (opcode == Opcodes.INVOKESTATIC && "java/lang/Math".equals(owner)
                                && "max".equals(callName) && "(DD)D".equals(callDesc)) {
                            found[0] = true;
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return found[0];
    }

    private static DynamicType.Builder<?> visitor(DynamicType.Builder<?> builder, String target,
                                                  Class<?> fallDistanceType, boolean usePositionChangeMethod,
                                                  boolean jumpUsesMathMax) {
        if (target.equals(ENTITY)) {
            return builder.visit(Advice.to(EyeAdvice.class).on(named("getEyePosition").and(takesArguments(float.class))));
        }
        if (target.equals(CONNECTION)) {
            return floatingClassifier(builder, usePositionChangeMethod);
        }
        return builder.visit(Advice.to(TickAdvice.class).on(named("tick").and(takesArguments(0))))
                .visit(Advice.to(TravelAdvice.class).on(named("travel").and(takesArguments(1))
                        .and(takesArgument(0, named("net.minecraft.world.phys.Vec3")))))
                .visit(Advice.to(FallAdvice.class).on(named("calculateFallDamage").and(takesArguments(fallDistanceType, float.class))))
                .visit(new AsmVisitorWrapper.ForDeclaredMethods().method(named("jumpFromGround").and(takesArguments(0)),
                        (type, method, visitor, context, pool, writer, reader) -> new MethodVisitor(Opcodes.ASM9, visitor) {
                            private int calls;
                            private boolean afterJumpPowerLoad;

                            private void emitJumpHook() {
                                this.calls++;
                                // Leave native jump checks, sprint impulse limits and synchronization flags in place.
                                super.visitVarInsn(Opcodes.ALOAD, 0);
                                super.visitFieldInsn(Opcodes.GETFIELD, ENTITY.replace('.', '/'), "uuid", "Ljava/util/UUID;");
                                super.visitInsn(Opcodes.DUP_X2);
                                super.visitInsn(Opcodes.POP);
                                super.visitVarInsn(Opcodes.ALOAD, 0);
                                super.visitInsn(Opcodes.DUP_X2);
                                super.visitInsn(Opcodes.POP);
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, BRIDGE.replace('.', '/'),
                                        "jump", "(Ljava/util/UUID;Ljava/lang/Object;D)D", false);
                            }

                            @Override
                            public void visitVarInsn(int opcode, int varIndex) {
                                super.visitVarInsn(opcode, varIndex);
                                this.afterJumpPowerLoad = !jumpUsesMathMax && opcode == Opcodes.FLOAD && varIndex == 1;
                            }

                            @Override
                            public void visitInsn(int opcode) {
                                super.visitInsn(opcode);
                                if (this.afterJumpPowerLoad && opcode == Opcodes.F2D) {
                                    this.afterJumpPowerLoad = false;
                                    emitJumpHook();
                                } else {
                                    this.afterJumpPowerLoad = false;
                                }
                            }

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean itf) {
                                this.afterJumpPowerLoad = false;
                                super.visitMethodInsn(opcode, owner, name, descriptor, itf);
                                if (jumpUsesMathMax && opcode == Opcodes.INVOKESTATIC && owner.equals("java/lang/Math")
                                        && name.equals("max") && descriptor.equals("(DD)D")) {
                                    emitJumpHook();
                                }
                            }

                            @Override
                            public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
                                this.afterJumpPowerLoad = false;
                                super.visitFieldInsn(opcode, owner, name, descriptor);
                            }

                            @Override
                            public void visitLdcInsn(Object value) {
                                this.afterJumpPowerLoad = false;
                                super.visitLdcInsn(value);
                            }

                            @Override
                            public void visitJumpInsn(int opcode, net.momirealms.craftengine.libraries.bytebuddy.jar.asm.Label label) {
                                this.afterJumpPowerLoad = false;
                                super.visitJumpInsn(opcode, label);
                            }

                            @Override
                            public void visitEnd() {
                                if (this.calls != 1) {
                                    throw new IllegalStateException("Native jump maximum changed: " + this.calls);
                                }
                                super.visitEnd();
                            }
                        }).writerFlags(ClassWriter.COMPUTE_MAXS));
    }

    private static DynamicType.Builder<?> floatingClassifier(DynamicType.Builder<?> builder, boolean usePositionChangeMethod) {
        final String owner = CONNECTION.replace('.', '/');
        final String bridge = BRIDGE.replace('.', '/');
        var matcher = usePositionChangeMethod
                ? named("handlePlayerPositionChange").and(takesArguments(
                        double.class, double.class, double.class, float.class, float.class, boolean.class, boolean.class))
                : named("handleMovePlayer").and(takesArguments(1));
        return builder.visit(new AsmVisitorWrapper.ForDeclaredMethods().method(matcher,
                (type, method, visitor, context, pool, writer, reader) -> new MethodVisitor(Opcodes.ASM9, visitor) {
                    private int thresholds;
                    private int support;

                    @Override
                    public void visitLdcInsn(Object value) {
                        if (Double.valueOf(-.03125D).equals(value)) {
                            thresholds++;
                            actorAndId();
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, bridge,
                                    "nativeY", "(DLjava/lang/Object;Ljava/util/UUID;)D", false);
                        }
                        super.visitLdcInsn(value);
                    }

                    @Override
                    public void visitMethodInsn(int op, String callOwner, String name, String descriptor, boolean itf) {
                        super.visitMethodInsn(op, callOwner, name, descriptor, itf);
                        if (op == Opcodes.INVOKEVIRTUAL && callOwner.equals(owner)
                                && name.equals("noBlocksAround") && descriptor.equals("(Lnet/minecraft/world/entity/Entity;)Z")) {
                            support++;
                            actorAndId();
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, bridge,
                                    "unsupported", "(ZLjava/lang/Object;Ljava/util/UUID;)Z", false);
                        }
                    }

                    private void actorAndId() {
                        super.visitVarInsn(Opcodes.ALOAD, 0);
                        super.visitFieldInsn(Opcodes.GETFIELD, owner, "player", "L" + PLAYER_INTERNAL + ";");
                        super.visitInsn(Opcodes.DUP);
                        super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, PLAYER_INTERNAL, "getUUID", "()Ljava/util/UUID;", false);
                    }

                    @Override
                    public void visitEnd() {
                        if (thresholds != 1 || support != 1) {
                            throw new IllegalStateException("Native floating classifier changed: " + thresholds + ", " + support);
                        }
                        super.visitEnd();
                    }
                }).writerFlags(ClassWriter.COMPUTE_MAXS));
    }

    public static final class TickAdvice {
        @Advice.OnMethodEnter
        public static void enter(@Advice.This Object actor, @Advice.FieldValue("uuid") UUID id) {
            if (ReverseGravityBridge.active) {
                ReverseGravityBridge.run(id, actor, "head");
            }
        }

        @Advice.OnMethodExit
        public static void exit(@Advice.This Object actor, @Advice.FieldValue("uuid") UUID id) {
            if (ReverseGravityBridge.active) {
                ReverseGravityBridge.run(id, actor, "tail");
            }
        }
    }

    public static final class TravelAdvice {
        @Advice.OnMethodExit
        public static void exit(@Advice.This Object actor, @Advice.FieldValue("uuid") UUID id) {
            if (ReverseGravityBridge.active) {
                ReverseGravityBridge.run(id, actor, "travel");
            }
        }
    }

    public static final class FallAdvice {
        @Advice.OnMethodEnter(skipOn = Advice.OnNonDefaultValue.class)
        public static boolean enter(@Advice.This Object actor, @Advice.FieldValue("uuid") UUID id) {
            return ReverseGravityBridge.active && ReverseGravityBridge.run(id, actor, "fall");
        }

        @Advice.OnMethodExit
        public static void exit(@Advice.Enter boolean active, @Advice.Return(readOnly = false) int damage) {
            if (active) {
                damage = 0;
            }
        }
    }

    public static final class EyeAdvice {
        @Advice.OnMethodExit
        public static void exit(@Advice.This Object actor,
                                @Advice.FieldValue("uuid") UUID id,
                                @Advice.Return(readOnly = false, typing = Assigner.Typing.DYNAMIC) Object eye) {
            if (ReverseGravityBridge.active) {
                eye = ReverseGravityBridge.eye(id, actor, eye);
            }
        }
    }

    @Override
    public boolean isEnemy(Entity entity) {
        return CraftEntityProxy.INSTANCE.getEntity(entity) instanceof Enemy;
    }

    @Override
    public Object sharedFlagsAccessor() {
        try {
            return SHARED_FLAGS_FIELD.get(null);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("Missing native entity flags", error);
        }
    }

    @Override
    public List<BlockPos> scanChunkLootBlocks(World world, int cx, int cz, BlockPos center) {
        ServerLevel level = (ServerLevel) BukkitAdaptor.adapt(world).minecraftWorld();
        LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
        if (chunk == null || chunk.getBlockEntities().isEmpty()) {
            return List.of();
        }
        List<BlockPos> result = null;
        for (BlockEntity entity : chunk.getBlockEntities().values()) {
            if (entity.isRemoved()) {
                continue;
            }
            Object loot;
            if (entity instanceof RandomizableContainerBlockEntity random) {
                loot = random.getLootTable();
            } else if (entity instanceof DecoratedPotBlockEntity pot) {
                loot = pot.getLootTable();
            } else if (entity instanceof BrushableBlockEntity brush) {
                loot = readBrushLoot(brush);
            } else {
                continue;
            }
            if (loot == null) {
                continue;
            }
            BlockPos pos = LocationUtils.fromBlockPos(entity.getBlockPos());
            if (WorldLiquorRules.treasure(center, pos)) {
                if (result == null) {
                    result = new ArrayList<>();
                }
                result.add(pos);
            }
        }
        return result == null ? List.of() : result;
    }

    @Override
    public boolean isMinecartContainer(Entity entity) {
        return MINECART_CONTAINER.isInstance(CraftEntityProxy.INSTANCE.getEntity(entity));
    }

    @Override
    public boolean isUnopenedMinecartContainer(Entity entity) {
        Object handle = CraftEntityProxy.INSTANCE.getEntity(entity);
        if (!MINECART_CONTAINER.isInstance(handle)) {
            return false;
        }
        try {
            return MINECART_LOOT.invoke(handle) != null;
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot inspect minecart loot table", error);
        }
    }

    @Override
    public int playerInputFlags(Player player) {
        if (InputAccess.GET_CURRENT_INPUT == null) {
            return 0;
        }
        try {
            Object input = InputAccess.GET_CURRENT_INPUT.invoke(player);
            boolean jump = (boolean) InputAccess.IS_JUMP.invoke(input);
            boolean forward = (boolean) InputAccess.IS_FORWARD.invoke(input);
            return (jump ? 1 : 0) | (forward ? 2 : 0);
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot read player input", error);
        }
    }

    @Override
    public boolean hasItemCooldown(Player player, ItemStack item) {
        if (CooldownAccess.HAS_ITEM == null) {
            return player.hasCooldown(item.getType());
        }
        try {
            return (boolean) CooldownAccess.HAS_ITEM.invoke(player, item);
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot inspect item cooldown", error);
        }
    }

    @Override
    public int getItemCooldown(Player player, ItemStack item) {
        if (CooldownAccess.GET_ITEM == null) {
            return player.getCooldown(item.getType());
        }
        try {
            return (int) CooldownAccess.GET_ITEM.invoke(player, item);
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot read item cooldown", error);
        }
    }

    @Override
    public void setItemCooldown(Player player, ItemStack item, int ticks) {
        if (CooldownAccess.SET_ITEM == null) {
            player.setCooldown(item.getType(), ticks);
            return;
        }
        try {
            CooldownAccess.SET_ITEM.invoke(player, item, ticks);
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot apply item cooldown", error);
        }
    }

    private static Field declaredField(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static MethodHandle brushLootGetter() {
        try {
            Field field = BrushableBlockEntity.class.getDeclaredField("lootTable");
            field.setAccessible(true);
            return MethodHandles.lookup().unreflectGetter(field)
                    .asType(MethodType.methodType(Object.class, BrushableBlockEntity.class));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static Object readBrushLoot(BrushableBlockEntity brush) {
        try {
            return BRUSH_LOOT_GETTER.invokeExact(brush);
        } catch (Throwable error) {
            if (error instanceof Error err) {
                throw err;
            }
            throw new IllegalStateException("Cannot inspect brushable loot table", error);
        }
    }

    private static void setBridgeActive(Field activeField, boolean value) {
        try {
            activeField.setBoolean(null, value);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("Cannot toggle reverse gravity bridge state", error);
        }
    }

    private static Method optionalMethod(Class<?> owner, String name, Class<?>... args) {
        try {
            return owner.getMethod(name, args);
        } catch (NoSuchMethodException missing) {
            return null;
        }
    }

    private static Method optionalDeclaredMethod(Class<?> owner, String name, Class<?>... args) {
        try {
            return owner.getDeclaredMethod(name, args);
        } catch (NoSuchMethodException missing) {
            return null;
        }
    }

    private static MethodHandle resolveExplode() {
        try {
            Method method = Level.class.getMethod("explode",
                    net.minecraft.world.entity.Entity.class, double.class, double.class, double.class,
                    float.class, boolean.class, Level.ExplosionInteraction.class);
            return MethodHandles.publicLookup().unreflect(method).asType(MethodType.methodType(
                    void.class, Level.class, net.minecraft.world.entity.Entity.class,
                    double.class, double.class, double.class, float.class, boolean.class,
                    Level.ExplosionInteraction.class));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot resolve Level.explode", error);
        }
    }

    private static MethodHandle firstPublicMethod(Class<?> owner, String... names) {
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        for (String name : names) {
            try {
                return lookup.unreflect(owner.getMethod(name));
            } catch (NoSuchMethodException missing) {
                // Try fallback MC version method name
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        }
        throw new IllegalStateException("None of " + String.join("/", names) + " found on " + owner.getName());
    }
}
