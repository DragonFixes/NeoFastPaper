package com.mohistmc.youer.perf;

import net.neoforged.bus.BusBuilderImpl;
import net.neoforged.bus.EventBus;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;

/**
 * The NeoForge game bus. During the parallel entity phase ({@link ParallelEntities#parallel}) each post runs under
 * the shared-state lock, so mod listeners (entity tick, damage, drops, ...) never run on two threads at once; at
 * every other time a post is the plain {@link EventBus} post after one volatile read.
 * <p>
 * It extends {@link EventBus} instead of wrapping it, so code that checks or casts the game bus's class still sees
 * the bus implementation it expects.
 */
public final class ParallelEventBus extends EventBus {
    public ParallelEventBus(final BusBuilder builder) {
        super((BusBuilderImpl) builder);
    }

    @Override
    public <T extends Event> T post(final T event) {
        if (!ParallelEntities.parallel) {
            return super.post(event);
        }
        final boolean held = ParallelEntities.lock();
        try {
            return super.post(event);
        } finally {
            ParallelEntities.unlock(held);
        }
    }

    @Override
    public <T extends Event> T post(final EventPriority phase, final T event) {
        if (!ParallelEntities.parallel) {
            return super.post(phase, event);
        }
        final boolean held = ParallelEntities.lock();
        try {
            return super.post(phase, event);
        } finally {
            ParallelEntities.unlock(held);
        }
    }
}
