package com.mohistmc.youer.perf;

import java.util.function.Predicate;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/**
 * {@code e -> e.distanceToSqr(body) <= rangeSqr && e.is(type)} with the cheap type match first. Both checks are pure,
 * so the same entities pass. A class rather than a lambda, so the caller's synthetic lambda methods keep their
 * vanilla numbering for mixins that target them.
 */
public record TypeFirstInRange(EntityType<?> type, LivingEntity body, int rangeSqr) implements Predicate<LivingEntity> {
    @Override
    public boolean test(final LivingEntity e) {
        return e.is(this.type) && e.distanceToSqr(this.body) <= this.rangeSqr;
    }
}
