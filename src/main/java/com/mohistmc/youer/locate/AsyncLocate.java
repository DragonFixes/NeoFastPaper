package com.mohistmc.youer.locate;

import com.google.common.base.Stopwatch;
import com.mojang.datafixers.util.Pair;
import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.commands.CommandResultCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceOrTagArgument;
import net.minecraft.commands.arguments.ResourceOrTagKeyArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.commands.LocateCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.dolphin.Dolphin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.item.EnderEyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Structure and biome searches for {@code /locate}, eyes of ender and dolphins on locate threads instead of the main
 * thread, ported from FastPaper and modelled on the Async Locator mod (bright_spark, MIT). A far search can take
 * seconds; on the main thread that freezes the server and can trip the watchdog.
 *
 * <p>Off unless {@code performance.async_locate.enabled} is set in {@code neofastpaper.yml}, because the answer arrives
 * a few ticks later. Which callers use it:
 * <ul>
 *   <li>{@code /locate structure} and {@code /locate biome} typed by a player or the console. Command blocks,
 *       functions, {@code execute store} and {@code return run} still search on the main thread, since they read the
 *       command's result in the same tick. {@code /locate poi} always does: POI data is main-thread only.</li>
 *   <li>Eyes of ender: the eye is thrown when the stronghold is found, not on the click.</li>
 *   <li>Dolphins fed fish: the dolphin waits in place until the treasure is found.</li>
 * </ul>
 *
 * <p>{@link io.papermc.paper.event.world.StructuresLocateEvent} still fires on the calling thread before the search
 * starts; the search itself is {@link ChunkGenerator#findNearestMapStructure} run with the event skipped
 * ({@link #skipLocateEvent}). Results are handed back through the server's task queue, so every caller handles them
 * on the main thread. The vanilla callers only gain an early branch into this class, so their bodies and lambdas keep
 * the shape mod mixins expect.
 */
public final class AsyncLocate {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static volatile boolean enabled;
    public static volatile boolean command = true;
    public static volatile boolean eyeOfEnder = true;
    public static volatile boolean dolphins = true;
    /** Locate threads; read once, when the first search starts. */
    public static volatile int threads = 2;
    /** Searches waiting beyond this are refused rather than piled up: each one can load or generate many chunks. */
    public static volatile int maxQueued = 64;

    private static final ThreadLocal<Boolean> SKIP_EVENT = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private AsyncLocate() {
    }

    /** True inside a search whose {@code StructuresLocateEvent} already fired on the calling thread. */
    public static boolean skipLocateEvent() {
        return SKIP_EVENT.get();
    }

    /**
     * Whether a {@code /locate} from this source searches off the main thread. Only sources whose result nobody reads:
     * a player or the console typing it, with no result callback ({@code execute store}, {@code return run}, command
     * blocks) and output not suppressed (functions).
     */
    public static boolean forCommand(final CommandSourceStack source) {
        return enabled && command
            && source.callback() == CommandResultCallback.EMPTY
            && !source.isSilent()
            && (source.getEntity() instanceof ServerPlayer || source.source == source.getServer());
    }

    public static boolean forEyeOfEnder() {
        return enabled && eyeOfEnder;
    }

    public static boolean forDolphins() {
        return enabled && dolphins;
    }

    // ------------------------------------------------------------------ searches

    /**
     * Starts a search for the nearest of {@code structures}, like {@link ChunkGenerator#findNearestMapStructure}
     * without claiming the structure. Call on the main thread: the locate event runs here, the search on a locate
     * thread.
     */
    public static CompletableFuture<@Nullable Pair<BlockPos, Holder<Structure>>> structure(
        final ServerLevel level, HolderSet<Structure> structures, BlockPos origin, int radius
    ) {
        if (SharedConstants.DEBUG_DISABLE_FEATURES || !level.worldGenSettings.options().generateStructures()) {
            return CompletableFuture.completedFuture(null);
        }
        boolean createReference = false;
        final List<org.bukkit.generator.structure.Structure> apiStructures = structures.stream().map(org.bukkit.craftbukkit.generator.structure.CraftStructure::minecraftHolderToBukkit).toList();
        if (!apiStructures.isEmpty()) {
            final io.papermc.paper.event.world.StructuresLocateEvent event = new io.papermc.paper.event.world.StructuresLocateEvent(
                level.getWorld(), org.bukkit.craftbukkit.util.CraftLocation.toBukkit(origin, level), apiStructures, radius, false);
            if (!event.callEvent()) {
                return CompletableFuture.completedFuture(null);
            }
            if (event.getResult() != null) {
                return CompletableFuture.completedFuture(Pair.of(
                    io.papermc.paper.util.MCUtil.toBlockPos(event.getResult().pos()),
                    org.bukkit.craftbukkit.generator.structure.CraftStructure.bukkitToMinecraftHolder(event.getResult().structure())));
            }
            origin = org.bukkit.craftbukkit.util.CraftLocation.toBlockPos(event.getOrigin());
            radius = event.getRadius();
            createReference = event.shouldFindUnexplored();
            structures = HolderSet.direct(org.bukkit.craftbukkit.generator.structure.CraftStructure::bukkitToMinecraftHolder, event.getStructures());
        }
        final ChunkGenerator generator = level.getChunkSource().getGenerator();
        final HolderSet<Structure> wanted = structures;
        final BlockPos from = origin;
        final int range = radius;
        if (createReference) {
            // A plugin asked for unexplored structures; claiming one raises reference counts the main thread owns.
            return CompletableFuture.completedFuture(searchWithoutEvent(generator, level, wanted, from, range, true));
        }
        return submit(() -> searchWithoutEvent(generator, level, wanted, from, range, false));
    }

    private static @Nullable Pair<BlockPos, Holder<Structure>> searchWithoutEvent(
        final ChunkGenerator generator, final ServerLevel level, final HolderSet<Structure> structures, final BlockPos origin,
        final int radius, final boolean createReference
    ) {
        final boolean previous = SKIP_EVENT.get();
        SKIP_EVENT.set(Boolean.TRUE);
        try {
            return generator.findNearestMapStructure(level, structures, origin, radius, createReference);
        } finally {
            SKIP_EVENT.set(previous);
        }
    }

    /** {@link #structure(ServerLevel, HolderSet, BlockPos, int)} for a structure tag; completes with the position. */
    public static CompletableFuture<@Nullable BlockPos> structure(
        final ServerLevel level, final TagKey<Structure> tag, final BlockPos origin, final int radius
    ) {
        final Optional<HolderSet.Named<Structure>> structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(tag);
        if (structures.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        return structure(level, structures.get(), origin, radius).thenApply(found -> found == null ? null : found.getFirst());
    }

    /**
     * Starts {@link ServerLevel#findClosestBiome3d} on a locate thread. The search only samples the biome noise, which
     * worldgen threads already do concurrently.
     */
    public static CompletableFuture<@Nullable Pair<BlockPos, Holder<Biome>>> biome(
        final ServerLevel level, final Predicate<Holder<Biome>> biomes, final BlockPos origin, final int radius,
        final int sampleResolutionHorizontal, final int sampleResolutionVertical
    ) {
        return submit(() -> level.findClosestBiome3d(biomes, origin, radius, sampleResolutionHorizontal, sampleResolutionVertical));
    }

    /**
     * Runs {@code handler} on the main thread once {@code search} is done, through the server's task queue (never
     * inline, even when the search is already complete). The handler gets the result or the failure, unwrapped. It is
     * skipped when {@code level} has been unloaded in the meantime.
     */
    public static <T> void onMain(final ServerLevel level, final CompletableFuture<T> search, final BiConsumer<@Nullable T, @Nullable Throwable> handler) {
        final MinecraftServer server = level.getServer();
        search.whenComplete((result, error) -> server.schedule(new TickTask(server.getTickCount(), () -> {
            if (server.getLevel(level.dimension()) != level) {
                return;
            }
            final Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
            if (cause != null && !(cause instanceof RejectedExecutionException)) {
                LOGGER.error("Async locate search in {} failed", level.dimension().identifier(), cause);
            }
            handler.accept(cause == null ? result : null, cause);
        })));
    }

    /** True when {@code error} means the locate queue was full, not that the search broke. */
    public static boolean isQueueFull(final @Nullable Throwable error) {
        return error instanceof RejectedExecutionException;
    }

    // ------------------------------------------------------------------ /locate

    /** {@code /locate structure} off the main thread; the answer is sent when the search finishes. */
    public static int locateStructure(
        final CommandSourceStack source, final ResourceOrTagKeyArgument.Result<Structure> resourceOrTag, final ServerLevel level,
        final HolderSet<Structure> target, final BlockPos sourcePos, final Stopwatch stopwatch
    ) {
        onMain(level, structure(level, target, sourcePos, 100), (found, error) -> {
            stopwatch.stop();
            if (sendFailure(source, error, resourceOrTag.asPrintable())) {
                return;
            }
            if (found == null) {
                source.sendFailure(Component.translatableEscape("commands.locate.structure.not_found", resourceOrTag.asPrintable()));
            } else {
                LocateCommand.showLocateResult(source, resourceOrTag, sourcePos, found, "commands.locate.structure.success", false, stopwatch.elapsed());
            }
        });
        return 1;
    }

    /** {@code /locate biome} off the main thread; the answer is sent when the search finishes. */
    public static int locateBiome(
        final CommandSourceStack source, final ResourceOrTagArgument.Result<Biome> elementOrTag, final BlockPos sourcePos, final Stopwatch stopwatch
    ) {
        final ServerLevel level = source.getLevel();
        onMain(level, biome(level, elementOrTag, sourcePos, 6400, 32, 64), (found, error) -> {
            stopwatch.stop();
            if (sendFailure(source, error, elementOrTag.asPrintable())) {
                return;
            }
            if (found == null) {
                source.sendFailure(Component.translatableEscape("commands.locate.biome.not_found", elementOrTag.asPrintable()));
            } else {
                LocateCommand.showLocateResult(source, elementOrTag, sourcePos, found, "commands.locate.biome.success", true, stopwatch.elapsed());
            }
        });
        return 1;
    }

    /** A search that finished without an answer, or a player who left meanwhile. True when nothing more is sent. */
    private static boolean sendFailure(final CommandSourceStack source, final @Nullable Throwable error, final String target) {
        if (source.getEntity() instanceof ServerPlayer player && player.hasDisconnected()) {
            return true;
        }
        if (error == null) {
            return false;
        }
        source.sendFailure(isQueueFull(error)
            ? Component.literal("Too many locate searches are running, try again in a moment")
            : Component.literal("An error occurred while locating " + target));
        return true;
    }

    // ------------------------------------------------------------------ eyes of ender

    /** Throws the eye once the stronghold is found, if the eye is still in the player's hand. */
    public static void throwEyeWhenFound(final EnderEyeItem item, final ServerLevel level, final Player player, final InteractionHand hand) {
        onMain(level, structure(level, StructureTags.EYE_OF_ENDER_LOCATED, player.blockPosition(), 100), (found, error) -> {
            final ItemStack held = player.getItemInHand(hand);
            if (found != null && !player.isRemoved() && player.level() == level && held.is(item)) {
                throwEye(item, level, player, held, found);
            }
        });
    }

    /** What {@code EnderEyeItem#use} does once it has the stronghold position. */
    private static void throwEye(final EnderEyeItem item, final ServerLevel level, final Player player, final ItemStack itemStack, final BlockPos nearestMapFeature) {
        final EyeOfEnder eyeOfEnder = new EyeOfEnder(level, player.getX(), player.getY(0.5), player.getZ());
        eyeOfEnder.setItem(itemStack);
        eyeOfEnder.signalTo(Vec3.atLowerCornerOf(nearestMapFeature));
        level.gameEvent(GameEvent.PROJECTILE_SHOOT, eyeOfEnder.position(), GameEvent.Context.of(player));
        if (!level.addFreshEntity(eyeOfEnder)) {
            return;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            CriteriaTriggers.USED_ENDER_EYE.trigger(serverPlayer, nearestMapFeature);
        }
        final float pitch = Mth.lerp(level.getRandom().nextFloat(), 0.33F, 0.5F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENDER_EYE_LAUNCH, SoundSource.NEUTRAL, 1.0F, pitch);
        itemStack.consume(1, player);
        player.awardStat(Stats.ITEM_USED.get(item));
    }

    // ------------------------------------------------------------------ dolphins

    /** The dolphin treasure goal, which waits while its search runs. */
    public interface TreasureSearch {
        @Nullable CompletableFuture<?> youer$locating();

        void youer$setLocating(@Nullable CompletableFuture<?> search);

        /** What the goal's start does once it has the search result. */
        void youer$useTreasure(ServerLevel level, @Nullable BlockPos treasurePos);
    }

    /** Starts the treasure search for a dolphin's goal; the goal waits until {@link TreasureSearch#youer$useTreasure}. */
    public static void findTreasure(final TreasureSearch goal, final Dolphin dolphin, final ServerLevel level, final BlockPos dolphinPos) {
        final CompletableFuture<@Nullable BlockPos> search = structure(level, StructureTags.DOLPHIN_LOCATED, dolphinPos, 50);
        goal.youer$setLocating(search);
        onMain(level, search, (found, error) -> {
            if (goal.youer$locating() != search) {
                return; // the goal stopped or started a new search meanwhile
            }
            goal.youer$setLocating(null);
            if (!dolphin.isRemoved() && dolphin.level() == level) {
                goal.youer$useTreasure(level, found);
            }
        });
    }

    // ------------------------------------------------------------------ pool

    private static <T> CompletableFuture<T> submit(final Supplier<T> search) {
        final CompletableFuture<T> future = new CompletableFuture<>();
        try {
            Pool.EXECUTOR.execute(() -> {
                try {
                    future.complete(search.get());
                } catch (final Throwable t) {
                    future.completeExceptionally(t);
                }
            });
        } catch (final RejectedExecutionException e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    /** Created on the first search, so a server with the switch off starts no threads. */
    private static final class Pool {
        private static final AtomicInteger COUNT = new AtomicInteger();
        static final ThreadPoolExecutor EXECUTOR = new ThreadPoolExecutor(
            Math.max(1, threads), Math.max(1, threads), 30L, TimeUnit.SECONDS, new LinkedBlockingQueue<>(Math.max(1, maxQueued)),
            runnable -> {
                final Thread thread = new Thread(net.neoforged.fml.util.thread.SidedThreadGroups.SERVER, runnable, "NeoFastPaper Locate Thread #" + COUNT.getAndIncrement());
                thread.setDaemon(true);
                thread.setUncaughtExceptionHandler((t, e) -> LOGGER.error("Uncaught exception in {}", t.getName(), e));
                return thread;
            },
            new ThreadPoolExecutor.AbortPolicy()
        );

        static {
            EXECUTOR.allowCoreThreadTimeOut(true);
        }
    }
}
