package com.jamplifier;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

public class ChatPatrolCommand implements CommandExecutor {

    private final ChatPatrol plugin;

    public ChatPatrolCommand(ChatPatrol plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String[] args) {
    	if (args.length == 0) {
            sender.sendMessage(Component.text("ChatPatrol Plugin is active!", NamedTextColor.AQUA));

            // Check the configuration for active features
            boolean wordFilterEnabled = plugin.getConfig().getBoolean("enable-word-filter");
            boolean spamFilterEnabled = plugin.getConfig().getBoolean("enable-spam-filter");
            boolean capsFilterEnabled = plugin.getConfig().getBoolean("enable-caps-filter");

            // Display the status of each feature
            sender.sendMessage(Component.text("Word Filter: ", NamedTextColor.GOLD)
                    .append(Component.text(wordFilterEnabled ? "Enabled" : "Disabled", wordFilterEnabled ? NamedTextColor.GREEN : NamedTextColor.RED)));
            sender.sendMessage(Component.text("Spam Filter: ", NamedTextColor.GOLD)
                    .append(Component.text(spamFilterEnabled ? "Enabled" : "Disabled", spamFilterEnabled ? NamedTextColor.GREEN : NamedTextColor.RED)));
            sender.sendMessage(Component.text("Caps Filter: ", NamedTextColor.GOLD)
                    .append(Component.text(capsFilterEnabled ? "Enabled" : "Disabled", capsFilterEnabled ? NamedTextColor.GREEN : NamedTextColor.RED)));

            return true;
        }

        // Handle "/cp reload" command
        if (args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("chatpatrol.admin")) {
                sender.sendMessage(Component.text("\"You don't have permission to use this command.\", NamedTextColor.RED"));
                return true;
            }

            plugin.reloadChatPatrolConfig();
            sender.sendMessage(Component.text("ChatPatrol config reloaded!", NamedTextColor.GREEN));
            return true;
        }

        return false;
    }
}

