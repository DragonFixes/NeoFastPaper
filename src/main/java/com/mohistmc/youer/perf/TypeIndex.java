package com.mohistmc.youer.perf;

import java.util.Arrays;
import java.util.List;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/**
 * The entries of a sensor's nearby-entity list that are of one entity type, in list order. An entity's type never
 * changes and the sensor never edits the list after handing it over, so the index stays exact for the life of the
 * memory that holds it. The size is kept so a list that did change is noticed and indexed again. Final fields
 * publish the array safely if another entity thread reads it.
 */
public record TypeIndex(EntityType<?> type, int size, LivingEntity[] entries) {
    public static TypeIndex of(final EntityType<?> type, final List<LivingEntity> list) {
        final int size = list.size();
        int count = 0;
        LivingEntity[] entries = new LivingEntity[Math.min(size, 4)];
        for (int i = 0; i < size; i++) {
            final LivingEntity entity = list.get(i);
            if (entity.is(type)) {
                if (count == entries.length) {
                    entries = Arrays.copyOf(entries, Math.min(size, count * 2));
                }
                entries[count++] = entity;
            }
        }
        return new TypeIndex(type, size, count == entries.length ? entries : Arrays.copyOf(entries, count));
    }

    public boolean matches(final EntityType<?> type, final List<LivingEntity> list) {
        return this.type == type && this.size == list.size();
    }
}
