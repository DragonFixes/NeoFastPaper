package com.mohistmc.youer.feature;

/**
 * Holds the {@code custom.infinite_power} switch from {@code neofastpaper.yml}.
 * <p>
 * Energy code in NeoForge and in mod mixins reads {@link #enabled} on every call, so the switch takes effect at once
 * on load, on {@code /youer reload} and on {@code /youer config infinite-power}. This class deliberately has no dependencies: it is touched from energy code
 * that can run before Youer's config (and Bukkit) is initialised.
 * <p>
 * While enabled, every energy storage Youer knows about reports itself full and pays out whatever is extracted from
 * it without running down:
 * <ul>
 *     <li>NeoForge's {@code SimpleEnergyHandler} and {@code ItemAccessEnergyHandler}, which most Forge Energy mods
 *     build their buffers and items on;</li>
 *     <li>AE2 grids, AE2 machines with an internal buffer, and AE2 powered items such as wireless terminals;</li>
 *     <li>Powah's energy storage, used by all of its generators, cells and machines.</li>
 *     <li>Refined Storage's energy buffers: controllers, portable grids and wireless grids and monitors.</li>
 * </ul>
 * A mod with its own energy implementation is not covered. Block buffers are kept topped up rather than faked, so
 * they stay full after the switch is turned off.
 */
public final class InfinitePower {

    public static volatile boolean enabled;

    private InfinitePower() {
    }
}
