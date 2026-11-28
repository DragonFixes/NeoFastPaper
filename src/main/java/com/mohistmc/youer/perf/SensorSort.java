package com.mohistmc.youer.perf;

import it.unimi.dsi.fastutil.longs.LongArrays;
import java.util.Arrays;
import java.util.List;
import net.minecraft.world.entity.Entity;

/**
 * Sorts brain-sensor entity lists by distance in the same order as
 * {@code list.sort(Comparator.comparingDouble(body::distanceToSqr))}, computing each distance once.
 * <p>
 * {@code NearestLivingEntitySensor} and {@code NearestItemSensor} sort everything in range every sensor tick. With a
 * comparator, TimSort computes two distances per comparison through a lambda. Here each distance is computed once and
 * the list is ordered by (distance, list position). A squared distance is never negative or NaN, and for those values
 * the raw bits of a double order exactly like {@code Double.compare}. Breaking ties by list position matches the
 * stable TimSort, so the order is identical, ties included.
 * <p>
 * Lists up to {@link #PACKED_MAX} long are sorted as one {@code long[]}: each element is the distance bits with the low
 * {@link #INDEX_BITS} bits replaced by the list position. Elements whose truncated distances are equal are then put
 * in exact (distance, position) order by an insertion pass over each such run. Longer lists use a two-array sort.
 */
public final class SensorSort {
    static final int INDEX_BITS = 12;
    static final long INDEX_MASK = (1L << INDEX_BITS) - 1;
    /** Lists longer than this have positions that do not fit in the index bits. */
    static final int PACKED_MAX = 1 << INDEX_BITS;

    private SensorSort() {
    }

    /**
     * Returns the positions of {@code keys} (non-negative raw double bits) in ascending (key, position) order, each in
     * the low {@link #INDEX_BITS} bits of an element. {@code keys.length} must be at most {@link #PACKED_MAX}.
     */
    static long[] packedOrder(final long[] keys) {
        final int size = keys.length;
        final long[] packed = new long[size];
        for (int i = 0; i < size; i++) {
            packed[i] = (keys[i] & ~INDEX_MASK) | i;
        }
        Arrays.sort(packed);
        int runStart = 0;
        for (int i = 1; i <= size; i++) {
            if (i == size || (packed[i] & ~INDEX_MASK) != (packed[runStart] & ~INDEX_MASK)) {
                if (i - runStart > 1) {
                    fixRun(packed, keys, runStart, i);
                }
                runStart = i;
            }
        }
        return packed;
    }

    /** Insertion sort of {@code packed[from, to)} by (full key, position); the run is already in position order. */
    private static void fixRun(final long[] packed, final long[] keys, final int from, final int to) {
        for (int i = from + 1; i < to; i++) {
            final long value = packed[i];
            final long key = keys[(int) (value & INDEX_MASK)];
            int j = i - 1;
            // positions within the run ascend, so an equal key never moves: ties keep position order
            while (j >= from && keys[(int) (packed[j] & INDEX_MASK)] > key) {
                packed[j + 1] = packed[j];
                j--;
            }
            packed[j + 1] = value;
        }
    }

    /** {@code list.sort(Comparator.comparingDouble(body::distanceToSqr))}, same order. */
    public static <E extends Entity> void byDistance(final List<E> list, final Entity body) {
        final int size = list.size();
        if (size < 2) {
            return;
        }
        final Object[] copy = list.toArray();
        final long[] keys = new long[size];
        for (int i = 0; i < size; i++) {
            keys[i] = Double.doubleToRawLongBits(body.distanceToSqr((Entity) copy[i]));
        }
        if (size <= PACKED_MAX) {
            final long[] packed = packedOrder(keys);
            for (int i = 0; i < size; i++) {
                @SuppressWarnings("unchecked") final E e = (E) copy[(int) (packed[i] & INDEX_MASK)];
                list.set(i, e);
            }
        } else {
            final long[] index = new long[size];
            for (int i = 0; i < size; i++) {
                index[i] = i;
            }
            LongArrays.quickSort(keys, index);
            for (int i = 0; i < size; i++) {
                @SuppressWarnings("unchecked") final E e = (E) copy[(int) index[i]];
                list.set(i, e);
            }
        }
    }
}
