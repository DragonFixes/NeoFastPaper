package com.mohistmc.youer.perf;

import ca.spottedleaf.moonrise.common.util.TickThread;
import ca.spottedleaf.moonrise.patches.chunk_system.scheduling.ChunkHolderManager;
import ca.spottedleaf.moonrise.patches.chunk_system.level.poi.PoiChunk;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.slf4j.Logger;

/**
 * Parallel entity ticking, ported from FastPaper (SwiftPaper patches 0045, 0046, 0048, 0052) and modelled on the
 * Async mod (github.com/AxalotLDev/Async).
 * <p>
 * <b>This changes gameplay ordering</b>: with it on, mobs tick at the same time on several threads, so which of two
 * mobs acts first in a tick is no longer fixed. It is off unless {@code performance.parallel_entities.enabled} is
 * set in {@code neofastpaper.yml}; with it off the original serial loop runs unchanged and every hook below is a
 * single volatile read.
 * <p>
 * Model:
 * <ul>
 * <li>Entities that must stay on the main thread ({@link #mustTickSync}) tick there, in their usual order, after
 *     the parallel phase. Entity types from mods are among them unless {@link #moddedMobs} is set: their code was
 *     never written for concurrent ticking.</li>
 * <li>The rest (vanilla mobs) are grouped by 4x4-chunk areas and the groups are ticked by worker threads plus the
 *     main thread. Workers are {@link TickThread}s in NeoForge's server thread group, so Paper's main-thread checks
 *     accept them and {@code EffectiveSide} reports the server side.</li>
 * <li>Everything that writes shared world state (block changes, entity add/remove/move, plugin and NeoForge
 *     events, damage, explosions, game events, scheduled ticks, POI claims, breeding, golem spawning, ...) runs
 *     under one reentrant lock while the parallel phase is active ({@link #lock}/{@link #unlock}). Reads (block
 *     states, entity searches) are not locked: Moonrise's entity storage tolerates one writer with readers.</li>
 * <li>Work a worker cannot do itself (blocking chunk loads, which drain the main thread's chunk queue; creating
 *     chunk holders) is handed to the main thread with {@link #callOnMain}; the main thread services such
 *     requests while it waits for the workers.</li>
 * </ul>
 */
public final class ParallelEntities {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Parallel entity ticking. Set from {@code performance.parallel_entities.enabled}. */
    public static volatile boolean enabled;
    /** Fewer parallel-capable entities than this in a world tick serially. */
    public static volatile int minParallel = 32;
    /** Worker threads; read once, when the pool starts. 0 picks min(8, cores - 1). */
    public static volatile int configuredThreads;
    /** Entity types from mods tick on the workers too, not just vanilla ones. */
    public static volatile boolean moddedMobs;
    /** Entity-to-entity pushes recorded during the phase and applied after it, so neither half is lost. */
    public static volatile boolean deferPushes = true;
    /** Parallel entity tracker: packets only, gameplay unchanged. */
    public static volatile boolean trackerEnabled;
    public static volatile int trackerMinParallel = 64;

    private static volatile Set<EntityType<?>> extraSync = Set.of();
    private static volatile List<String> extraSyncIds = List.of();
    private static volatile boolean extraSyncResolved = true;

    /** True only while a world's parallel phase runs. All lock helpers are no-ops otherwise. */
    public static volatile boolean parallel;
    /** The one lock serialising shared-state writes during the parallel phase. */
    public static final ReentrantLock LOCK = new ReentrantLock();

    private static volatile Thread mainThread;
    private static final ConcurrentLinkedQueue<MainRequest<?>> MAIN_REQUESTS = new ConcurrentLinkedQueue<>();
    private static volatile ExecutorService pool;
    private static volatile int threads;

    public static final AtomicLong PARALLEL_TICKS = new AtomicLong();
    public static final AtomicLong PARALLEL_ENTITY_TICKS = new AtomicLong();
    public static final AtomicLong SYNC_ENTITY_TICKS = new AtomicLong();
    public static final AtomicLong WORKER_ENTITY_TICKS = new AtomicLong();
    public static final AtomicLong MAIN_REQUESTS_SERVED = new AtomicLong();
    public static final AtomicLong PARALLEL_TRACKER_TICKS = new AtomicLong();
    public static final AtomicLong DEFERRED_PUSHES = new AtomicLong();

    private ParallelEntities() {
    }

    /** Sets the extra main-thread entity types (ids such as {@code minecraft:zombie}); resolved on first use. */
    public static void setExtraSync(final List<String> ids) {
        extraSyncIds = List.copyOf(ids);
        extraSyncResolved = false;
    }

    // ------------------------------------------------------------------ locking

    /**
     * Takes the shared-state lock if the parallel phase is active and this is the main thread or an entity worker.
     * Pass the result to {@link #unlock}.
     */
    public static boolean lock() {
        if (!parallel) {
            return false;
        }
        if (Thread.currentThread() == mainThread) {
            if (SERVING.get()) {
                return false; // the worker this request came from holds LOCK and waits for us
            }
            // the main thread keeps serving worker requests while it waits, or a worker that holds the lock and
            // waits for the main thread would deadlock it
            while (!LOCK.tryLock()) {
                if (!serveMainRequests()) {
                    Thread.onSpinWait();
                }
            }
            return true;
        }
        if (!(Thread.currentThread() instanceof Worker)) {
            // Chunk-system, IO and async threads run alongside the main thread's tick in serial mode too, so the
            // phase owes them no ordering. They must never wait here: a worker holding LOCK can be waiting on the
            // main thread, which can be waiting on them (a POI or chunk load), and that cycle never resolves.
            return false;
        }
        LOCK.lock();
        return true;
    }

    public static void unlock(final boolean held) {
        if (held) {
            LOCK.unlock();
        }
    }

    /**
     * {@link #lock()} without a result, for hooks in vanilla methods: a {@code boolean} local there would shift the
     * slots of every later local, which mod mixins capture by index or ordinal. Pair with {@link #exit()} in a
     * {@code finally}.
     */
    public static void enter() {
        if (parallel) {
            lock();
        }
    }

    /**
     * Releases what {@link #enter()} took. Holding {@link #LOCK} here always means the matching {@code enter()} took
     * it: an {@code enter()} that took nothing ran with the phase off, or on the main thread serving a worker's
     * request, and the worker, not this thread, holds the lock then.
     */
    public static void exit() {
        if (LOCK.isHeldByCurrentThread()) {
            LOCK.unlock();
        }
    }

    public static boolean isWorker() {
        return Thread.currentThread() instanceof Worker;
    }

    // ------------------------------------------------------------------ main-thread requests

    private static final class MainRequest<T> {
        final Supplier<T> task;
        final Thread waiter = Thread.currentThread();
        volatile boolean done;
        T result;
        Throwable failure;

        MainRequest(final Supplier<T> task) {
            this.task = task;
        }
    }

    /**
     * Runs {@code task} on the main thread and returns its result. Off the parallel phase, or on the main thread,
     * it just runs. A worker holds the shared lock for the duration, so the task runs while no other worker writes
     * shared state.
     */
    public static <T> T callOnMain(final Supplier<T> task) {
        if (!parallel || !isWorker()) {
            return task.get();
        }
        final boolean held = lock();
        try {
            final MainRequest<T> request = new MainRequest<>(task);
            MAIN_REQUESTS.add(request);
            final Thread main = mainThread;
            if (main != null) {
                LockSupport.unpark(main);
            }
            while (!request.done) {
                LockSupport.parkNanos(request, 100_000L);
            }
            if (request.failure != null) {
                if (request.failure instanceof RuntimeException e) {
                    throw e;
                }
                if (request.failure instanceof Error e) {
                    throw e;
                }
                throw new RuntimeException(request.failure);
            }
            return request.result;
        } finally {
            unlock(held);
        }
    }

    /** A blocking chunk load from a worker, run on the main thread, which drains the chunk queue. */
    public static ChunkAccess syncLoadOnMain(final ServerChunkCache cache, final int chunkX, final int chunkZ, final ChunkStatus toStatus) {
        return callOnMain(() -> cache.getChunk(chunkX, chunkZ, toStatus, true));
    }

    /** A POI chunk load from a worker, run on the main thread: chunk holders are only created there. */
    public static PoiChunk loadPoiChunkOnMain(final ChunkHolderManager manager, final int chunkX, final int chunkZ) {
        return callOnMain(() -> manager.loadPoiChunk(chunkX, chunkZ));
    }

    /** Main thread: runs queued worker requests. The requesting worker holds the lock, so this does not take it. */
    private static boolean serveMainRequests() {
        boolean any = false;
        MainRequest<?> request;
        while ((request = MAIN_REQUESTS.poll()) != null) {
            any = true;
            serve(request);
        }
        return any;
    }

    private static <T> void serve(final MainRequest<T> request) {
        // the worker that asked holds LOCK, so the main thread has exclusive write access: lock() calls inside the
        // task fall through instead of waiting for the worker's lock
        SERVING.set(Boolean.TRUE);
        try {
            request.result = request.task.get();
        } catch (final Throwable t) {
            request.failure = t;
        } finally {
            SERVING.set(Boolean.FALSE);
            MAIN_REQUESTS_SERVED.incrementAndGet();
            request.done = true;
            LockSupport.unpark(request.waiter);
        }
    }

    private static final ThreadLocal<Boolean> SERVING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    // ------------------------------------------------------------------ deferred list compaction

    private static final ArrayList<Runnable> COMPACT_AFTER_PHASE = new ArrayList<>();

    /** Moonrise entity lists with slots cleared during the phase; called under {@link #LOCK} (all removals are). */
    public static void compactAfterPhase(final Runnable compact) {
        COMPACT_AFTER_PHASE.add(compact);
    }

    private static void compactLists() {
        for (int i = 0, len = COMPACT_AFTER_PHASE.size(); i < len; i++) {
            COMPACT_AFTER_PHASE.get(i).run();
        }
        COMPACT_AFTER_PHASE.clear();
    }

    // ------------------------------------------------------------------ deferred entity pushes

    /** One thread's pushes recorded during the parallel phase: entity, dx, dz triples. */
    private static final class PushBuffer {
        final ArrayList<Entity> entities = new ArrayList<>();
        double[] motion = new double[64];
        int size;

        void add(final Entity entity, final double dx, final double dz) {
            if (this.size * 2 + 2 > this.motion.length) {
                this.motion = Arrays.copyOf(this.motion, this.motion.length * 2);
            }
            this.entities.add(entity);
            this.motion[this.size * 2] = dx;
            this.motion[this.size * 2 + 1] = dz;
            this.size++;
        }
    }

    private static final ConcurrentLinkedQueue<PushBuffer> PUSH_BUFFERS = new ConcurrentLinkedQueue<>();
    private static final ThreadLocal<PushBuffer> PUSH_BUFFER = ThreadLocal.withInitial(() -> {
        final PushBuffer buffer = new PushBuffer();
        PUSH_BUFFERS.add(buffer);
        return buffer;
    });

    /**
     * Records one half of an entity-to-entity push ({@code Entity#push(Entity)}) during the parallel phase. The
     * pushed entity may be ticking on another thread, writing its own motion; a direct read-add-write from here
     * would lose one of the two updates, so entities would separate less and cram together. Applied on the main
     * thread by {@link #applyDeferredPushes} right after the phase.
     */
    public static void deferPush(final Entity entity, final double dx, final double dz) {
        PUSH_BUFFER.get().add(entity, dx, dz);
    }

    private static void applyDeferredPushes() {
        long applied = 0;
        for (final PushBuffer buffer : PUSH_BUFFERS) {
            for (int i = 0; i < buffer.size; i++) {
                final Entity entity = buffer.entities.get(i);
                if (!entity.isRemoved()) {
                    entity.push(buffer.motion[i * 2], 0.0, buffer.motion[i * 2 + 1]);
                }
            }
            applied += buffer.size;
            buffer.entities.clear();
            buffer.size = 0;
        }
        if (applied > 0) {
            DEFERRED_PUSHES.addAndGet(applied);
        }
    }

    /**
     * Number of distinct non-passenger entities in {@code entities}. During the parallel phase an entity search can
     * list an entity twice (it moved to another chunk or section while the search walked them); entity cramming
     * counts the search result, so a duplicate could deal cramming damage a serial tick never would.
     */
    public static int countDistinctNonPassengers(final List<? extends Entity> entities) {
        final Set<Entity> seen = Collections.newSetFromMap(new IdentityHashMap<>(entities.size() * 2));
        int count = 0;
        for (final Entity entity : entities) {
            if (!entity.isPassenger() && seen.add(entity)) {
                count++;
            }
        }
        return count;
    }

    // ------------------------------------------------------------------ classification

    /** Entities that tick on the main thread: as in Async, plus a few kept serial for item, raid and boss safety. */
    public static boolean mustTickSync(final Entity entity) {
        if (!(entity instanceof Mob)) {
            return true; // players, projectiles, vehicles, items, xp, falling blocks, tnt, markers, displays ...
        }
        if (entity.isPassenger() || entity.isVehicle() || entity.portalProcess != null || entity.isMultipartEntity()) {
            return true;
        }
        if (entity instanceof Shulker || entity instanceof EnderDragon || entity instanceof WitherBoss
            || entity instanceof Raider || entity instanceof CopperGolem) {
            return true;
        }
        final EntityType<?> type = entity.getType();
        if (!moddedMobs && !"minecraft".equals(BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace())) {
            return true;
        }
        if (!extraSyncResolved) {
            resolveExtraSync();
        }
        final Set<EntityType<?>> extra = extraSync;
        return !extra.isEmpty() && extra.contains(type);
    }

    /**
     * Entities whose tracker update stays on the main thread: players (their own connection state), item frames (map
     * data shared between frames), and entity types from mods unless {@link #moddedMobs} is set.
     */
    public static boolean mustTrackSync(final Entity entity) {
        if (entity instanceof net.minecraft.server.level.ServerPlayer || entity instanceof net.minecraft.world.entity.decoration.ItemFrame) {
            return true;
        }
        return !moddedMobs && !"minecraft".equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace());
    }

    private static synchronized void resolveExtraSync() {
        if (extraSyncResolved) {
            return;
        }
        final Set<EntityType<?>> resolved = new HashSet<>();
        for (final String raw : extraSyncIds) {
            final String id = raw.trim().toLowerCase(Locale.ROOT);
            if (id.isEmpty()) {
                continue;
            }
            final Identifier key = Identifier.tryParse(id);
            final EntityType<?> type = key == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null);
            if (type == null) {
                LOGGER.warn("[NeoFastPaper] performance.parallel_entities.sync_types: unknown entity type {}", id);
            } else {
                resolved.add(type);
            }
        }
        extraSync = resolved;
        extraSyncResolved = true;
    }

    // ------------------------------------------------------------------ the tick

    private static final class Worker extends TickThread {
        Worker(final Runnable run, final String name) {
            super(net.neoforged.fml.util.thread.SidedThreadGroups.SERVER, run, name);
        }
    }

    private static ExecutorService pool() {
        ExecutorService ret = pool;
        if (ret == null) {
            synchronized (ParallelEntities.class) {
                ret = pool;
                if (ret == null) {
                    final int count = configuredThreads > 0 ? configuredThreads : Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors() - 1));
                    final AtomicInteger ids = new AtomicInteger();
                    final ThreadPoolExecutor executor = new ThreadPoolExecutor(count, count, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(), run -> {
                        final Worker worker = new Worker(run, "NeoFastPaper Entity Worker #" + ids.incrementAndGet());
                        worker.setDaemon(true);
                        worker.setUncaughtExceptionHandler((t, e) -> LOGGER.error("[NeoFastPaper] uncaught exception in {}", t.getName(), e));
                        return worker;
                    });
                    executor.prestartAllCoreThreads();
                    threads = count;
                    pool = ret = executor;
                    LOGGER.info("[NeoFastPaper] parallel entity ticking: {} worker threads", count);
                }
            }
        }
        return ret;
    }

    /**
     * Ticks one world's entity tick list. {@code entities} is the snapshot of the tick list in its normal order;
     * {@code tickOne} is the body of the original loop for one entity (despawn check, vehicle check, guarded tick).
     */
    public static void tickEntities(final ServerLevel level, final List<Entity> entities, final Consumer<Entity> tickOne) {
        final List<Entity> parallelEntities = new ArrayList<>();
        final List<Entity> syncEntities = new ArrayList<>();
        for (final Entity entity : entities) {
            if (mustTickSync(entity)) {
                syncEntities.add(entity);
            } else {
                parallelEntities.add(entity);
            }
        }
        if (parallelEntities.size() < minParallel) {
            entities.forEach(tickOne); // too little work: plain serial loop, original order
            return;
        }

        runTasks(buildTasks(parallelEntities, tickOne));
        applyDeferredPushes();
        PARALLEL_TICKS.incrementAndGet();
        PARALLEL_ENTITY_TICKS.addAndGet(parallelEntities.size());
        SYNC_ENTITY_TICKS.addAndGet(syncEntities.size());

        // main-thread entities in their usual relative order
        syncEntities.forEach(tickOne);
    }

    /**
     * Runs {@code tasks} on the worker threads and the calling (main) thread, with the parallel phase active
     * (shared-state writes take {@link #LOCK}); returns when all are done. Must be called on the main thread.
     */
    public static void runTasks(final Runnable[] tasks) {
        final ExecutorService executor = pool();
        final AtomicInteger next = new AtomicInteger();
        final int helpers = Math.max(0, Math.min(threads, tasks.length - 1));
        final CountDownLatch done = new CountDownLatch(helpers);
        final Runnable runner = () -> {
            int i;
            while ((i = next.getAndIncrement()) < tasks.length) {
                try {
                    tasks[i].run();
                } catch (final Throwable t) {
                    LOGGER.error("[NeoFastPaper] parallel task failed", t);
                }
            }
        };

        final Thread main = Thread.currentThread();
        mainThread = main;
        parallel = true;
        try {
            for (int i = 0; i < helpers; i++) {
                executor.execute(() -> {
                    try {
                        runner.run();
                    } finally {
                        done.countDown();
                        LockSupport.unpark(main);
                    }
                });
            }
            runner.run(); // the main thread takes tasks too
            while (done.getCount() > 0) {
                if (!serveMainRequests()) {
                    LockSupport.parkNanos(done, 50_000L);
                }
            }
            serveMainRequests();
        } finally {
            parallel = false;
            compactLists();
        }
    }

    /** Splits {@code items} into about four tasks per thread, in list order, and runs them with {@link #runTasks}. */
    public static <T> void forEachParallel(final List<T> items, final Consumer<T> action) {
        pool();
        final int target = Math.max(1, items.size() / ((threads + 1) * 4));
        final List<Runnable> tasks = new ArrayList<>();
        for (int from = 0; from < items.size(); from += target) {
            final List<T> slice = items.subList(from, Math.min(items.size(), from + target));
            tasks.add(() -> {
                for (final T item : slice) {
                    action.accept(item);
                }
            });
        }
        runTasks(tasks.toArray(new Runnable[0]));
    }

    /** Groups entities by 4x4-chunk area (spatial locality, as Async) and packs groups into tasks. */
    private static Runnable[] buildTasks(final List<Entity> entities, final Consumer<Entity> tickOne) {
        pool();
        final Long2ObjectMap<List<Entity>> byArea = new Long2ObjectOpenHashMap<>();
        for (final Entity entity : entities) {
            final long key = ((long) (entity.getBlockX() >> 6) << 32) | ((entity.getBlockZ() >> 6) & 0xFFFFFFFFL);
            byArea.computeIfAbsent(key, k -> new ArrayList<>()).add(entity);
        }
        final long[] keys = byArea.keySet().toLongArray();
        Arrays.sort(keys);
        final int target = Math.max(1, entities.size() / ((threads + 1) * 4));
        final List<Runnable> tasks = new ArrayList<>();
        List<Entity> current = new ArrayList<>();
        for (final long key : keys) {
            for (final Entity entity : byArea.get(key)) { // big areas are sliced, as in Async
                current.add(entity);
                if (current.size() >= target) {
                    tasks.add(task(current, tickOne));
                    current = new ArrayList<>();
                }
            }
        }
        if (!current.isEmpty()) {
            tasks.add(task(current, tickOne));
        }
        return tasks.toArray(new Runnable[0]);
    }

    private static Runnable task(final List<Entity> group, final Consumer<Entity> tickOne) {
        return () -> {
            final boolean worker = isWorker();
            for (final Entity entity : group) {
                tickOne.accept(entity);
            }
            if (worker) {
                WORKER_ENTITY_TICKS.addAndGet(group.size());
            }
        };
    }
}
