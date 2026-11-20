package com.mohistmc.youer.util;

import java.util.concurrent.CompletableFuture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.ChunkEntities;
import net.minecraft.world.level.entity.EntityPersistentStorage;
import net.minecraft.world.level.entity.LevelCallback;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;

/**
 * Builds the value of {@code ServerLevel.entityManager}, a field Paper's chunk system has no use for: entities
 * live in Moonrise's entity lookup instead. Mods still reach the vanilla field through mixin accessors (Chunky
 * ticks it while the server is paused), so it holds an empty manager that never receives a chunk or an entity.
 * Every operation on it finds nothing to do, and its storage loads and saves nothing, except adding a new
 * entity, which goes to Moonrise's entity lookup.
 */
public final class InertEntitySectionManager {

    private InertEntitySectionManager() {
    }

    public static PersistentEntitySectionManager<Entity> create() {
        return new ForwardingManager();
    }

    /**
     * Plugins that spawn their own NMS entities (GSit's seats) look up this field by type and call
     * {@code addNewEntity} on it when it exists. An entity added only to this manager is never ticked or
     * tracked, so clients never see it and anything riding it desyncs. New entities therefore go to the
     * entity lookup of the entity's own level, the same place {@code ServerLevel.addFreshEntity} puts them.
     */
    private static final class ForwardingManager extends PersistentEntitySectionManager<Entity> {
        ForwardingManager() {
            super(Entity.class, new NoCallbacks(), new NoStorage());
        }

        @Override
        public boolean addNewEntity(Entity entity) {
            return ((ca.spottedleaf.moonrise.patches.chunk_system.level.ChunkSystemLevel) entity.level())
                .moonrise$getEntityLookup().addNewEntity(entity, true);
        }

        @Override
        public boolean addNewEntityWithoutEvent(Entity entity) {
            return ((ca.spottedleaf.moonrise.patches.chunk_system.level.ChunkSystemLevel) entity.level())
                .moonrise$getEntityLookup().addNewEntity(entity, false);
        }
    }

    private static final class NoStorage implements EntityPersistentStorage<Entity> {
        @Override
        public CompletableFuture<ChunkEntities<Entity>> loadEntities(ChunkPos pos) {
            return CompletableFuture.completedFuture(new ChunkEntities<>(pos, java.util.List.of()));
        }

        @Override
        public void storeEntities(ChunkEntities<Entity> chunk) {
        }

        @Override
        public void flush(boolean flushStorage) {
        }
    }

    private static final class NoCallbacks implements LevelCallback<Entity> {
        @Override public void onCreated(Entity entity) {}
        @Override public void onDestroyed(Entity entity) {}
        @Override public void onTickingStart(Entity entity) {}
        @Override public void onTickingEnd(Entity entity) {}
        @Override public void onTrackingStart(Entity entity) {}
        @Override public void onTrackingEnd(Entity entity) {}
        @Override public void onSectionChange(Entity entity) {}
    }
}
