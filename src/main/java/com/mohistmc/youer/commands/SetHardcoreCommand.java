package com.mohistmc.youer.commands;

import com.mohistmc.youer.feature.Hardcore;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.World;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.NotNull;

/**
 * {@code /sethardcore (<true|false>)}: turns hardcore on or off for the sender's world (the main world when run from
 * the console), or with no argument shows it. The overworld, nether and end of the main save change together; see
 * {@link Hardcore}.
 * <p>
 * A client only learns hardcore when it joins, so players already online keep their current hearts and death
 * screen until they rejoin; they are told so.
 */
public class SetHardcoreCommand extends Command {

    private static final List<String> VALUES = List.of("true", "false");

    public SetHardcoreCommand(String name) {
        super(name);
        this.description = "Turns hardcore on or off for the current world";
        this.usageMessage = "/sethardcore <true|false>";
        this.setPermission("youer.command.sethardcore");
    }

    @Override
    public @NotNull List<String> tabComplete(@NotNull CommandSender sender, @NotNull String alias, String[] args) {
        List<String> list = new ArrayList<>();
        if (args.length == 1 && testPermissionSilent(sender)) {
            for (String value : VALUES) {
                if (value.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    list.add(value);
                }
            }
        }
        return list;
    }

    @Override
    public boolean execute(@NotNull CommandSender sender, @NotNull String commandLabel, String[] args) {
        if (!testPermission(sender)) {
            return false;
        }
        World world;
        if (sender instanceof Entity entity) {
            world = entity.getWorld();
        } else if (sender instanceof BlockCommandSender block) {
            world = block.getBlock().getWorld();
        } else {
            world = Bukkit.getWorlds().getFirst();
        }
        ServerLevel level = ((CraftWorld) world).getHandle();

        if (args.length == 0) {
            List<String> states = new ArrayList<>();
            for (ServerLevel member : Hardcore.group(level)) {
                states.add(member.getWorld().getName() + "=" + member.getLevelData().isHardcore());
            }
            sender.sendMessage(ChatColor.GRAY + "Hardcore: " + String.join(", ", states));
            sender.sendMessage(ChatColor.GRAY + "Usage: " + this.usageMessage);
            return true;
        }
        if (args.length != 1 || !VALUES.contains(args[0].toLowerCase(Locale.ROOT))) {
            sender.sendMessage(ChatColor.RED + "Usage: " + this.usageMessage);
            return false;
        }
        boolean hardcore = Boolean.parseBoolean(args[0]);

        List<ServerLevel> changed = Hardcore.set(level, hardcore);
        List<String> names = new ArrayList<>(changed.size());
        for (ServerLevel member : changed) {
            names.add(member.getWorld().getName());
        }
        sender.sendMessage(ChatColor.GREEN + "Hardcore " + (hardcore ? "enabled" : "disabled") + " for " + String.join(", ", names)
                + (hardcore ? " (difficulty set to hard)" : "") + ".");

        int notified = 0;
        for (ServerLevel member : changed) {
            for (ServerPlayer player : member.players()) {
                player.getBukkitEntity().sendMessage(ChatColor.YELLOW + "Hardcore was " + (hardcore ? "enabled" : "disabled")
                        + " for this world. Rejoin to update your hearts and death screen.");
                notified++;
            }
        }
        if (notified > 0) {
            sender.sendMessage(ChatColor.YELLOW + "" + notified + " online player(s) must rejoin to see the change.");
        }
        return true;
    }
}
