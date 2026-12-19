package com.simplesetupmc.chatpatrol.commands;

import java.util.Arrays;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

import com.simplesetupmc.chatpatrol.MainClass;
import com.simplesetupmc.chatpatrol.checks.BlacklistCheck;
import com.simplesetupmc.chatpatrol.managers.ConfigManager;
import com.simplesetupmc.chatpatrol.managers.RemoteListManager;

public class Reload implements CommandExecutor {

    private final MainClass plugin;

    public Reload(MainClass plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        ConfigManager configManager = plugin.getConfigManager();

        if (args.length == 0) {
            sender.sendMessage(ChatColor.AQUA + "ChatPatrol Plugin is active!");
            sender.sendMessage(ChatColor.GOLD + "Word Filter: "
                    + (configManager.isWordFilterEnabled() ? ChatColor.GREEN + "Enabled" : ChatColor.RED + "Disabled"));
            sender.sendMessage(ChatColor.GOLD + "Spam Filter: "
                    + (configManager.isSpamFilterEnabled() ? ChatColor.GREEN + "Enabled" : ChatColor.RED + "Disabled"));
            sender.sendMessage(ChatColor.GOLD + "Caps Filter: "
                    + (configManager.isCapsFilterEnabled() ? ChatColor.GREEN + "Enabled" : ChatColor.RED + "Disabled"));
            sender.sendMessage(ChatColor.GOLD + "Remote Lists: " + remoteStatus(configManager.getRemoteLists()));
            return true;
        }

        if (args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("chatpatrol.admin")) {
                sender.sendMessage(ChatColor.RED + "You don't have permission to use this command.");
                return true;
            }

            plugin.reloadChatPatrolConfig();
            sender.sendMessage(ChatColor.GREEN + "ChatPatrol config reloaded!");
            return true;
        }

        if (args[0].equalsIgnoreCase("test")) {
            if (!sender.hasPermission("chatpatrol.admin")) {
                sender.sendMessage(ChatColor.RED + "You don't have permission to use this command.");
                return true;
            }
            if (args.length < 2) {
                sender.sendMessage(ChatColor.RED + "Usage: /" + label + " test <message>");
                return true;
            }

            String text = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
            BlacklistCheck.Trigger trigger = plugin.getBlacklistCheck().findTrigger(text);
            if (!configManager.isWordFilterEnabled()) {
                sender.sendMessage(ChatColor.YELLOW + "Note: the word filter is currently disabled, so live messages are not being checked.");
            }
            if (trigger == null) {
                sender.sendMessage(ChatColor.GREEN + "Not flagged: " + ChatColor.WHITE + text);
            } else {
                sender.sendMessage(ChatColor.RED + "Flagged: " + ChatColor.WHITE + text);
                sender.sendMessage(ChatColor.GOLD + "Triggered by " + trigger.type() + ": " + ChatColor.WHITE + trigger.entry());
                sender.sendMessage(ChatColor.GOLD + "Matched text: " + ChatColor.WHITE + trigger.matched());
                sender.sendMessage(ChatColor.GOLD + "Checked as: " + ChatColor.WHITE + trigger.checkedText());
            }
            return true;
        }

        sender.sendMessage(ChatColor.RED + "Usage: /" + label + " [reload|test <message>]");
        return true;
    }

    private String remoteStatus(RemoteListManager remote) {
        if (!remote.isEnabled()) return ChatColor.RED + "Disabled";
        return ChatColor.GREEN.toString() + remote.getLoadedCount() + "/" + remote.getConfiguredCount() + " loaded "
                + ChatColor.GRAY + "(" + remote.getWords().size() + " words, " + remote.getPatterns().size() + " patterns)";
    }
}