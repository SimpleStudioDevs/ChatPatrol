package com.jamplifier;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;


import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class ChatListener implements Listener {

    private final ChatPatrol plugin;
    private final HashMap<UUID, Long> lastMessageTime = new HashMap<>();
    private final HashMap<UUID, Integer> messageCount = new HashMap<>();

    public ChatListener(ChatPatrol plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        String originalMessage = PlainTextComponentSerializer.plainText().serialize(event.message());// Keep the original message
        String message = originalMessage.toLowerCase(); // Lowercase version for word filter

        // Check for blacklisted words
        if (plugin.getConfig().getBoolean("enable-word-filter")) {
            checkForBlacklistedWords(event, player, message);
        }

        // Check for spam
        if (plugin.getConfig().getBoolean("enable-spam-filter")) {
            checkForSpam(event, player, player.getUniqueId());
        }

        // Check for caps filter
        if (plugin.getConfig().getBoolean("enable-caps-filter")) {
            checkForExcessiveCaps(event, player, originalMessage);
        }
        // Check for help request
        if (plugin.getConfig().getBoolean("enable-help-reply")) {
            checkForHelp(player, message);
        }
    }
    
    @EventHandler
    public void onAnvilRename(InventoryClickEvent event) {
        if (!(event.getInventory() instanceof AnvilInventory)) return;
        if (event.getSlotType() != InventoryType.SlotType.RESULT) return;

        Player player = (Player) event.getWhoClicked();
        ItemStack result = event.getCurrentItem();
        if (result == null || !result.hasItemMeta() || !result.getItemMeta().hasDisplayName()) return;

        String displayName = Objects.requireNonNull(result.getItemMeta().displayName()).toString().toLowerCase();
        List<String> blacklistedWords = plugin.getConfig().getStringList("blacklisted-words");

        for (String word : blacklistedWords) {
            if (displayName.contains(word)) {
                event.setCancelled(true);
                player.sendMessage(Component.text("You cannot name items with inappropriate words.", NamedTextColor.RED));
                logPunishment(player, "Anvil Rename", displayName);

                // Run punishment command
                String punishmentCommand = plugin.getConfig().getString("punishments.blacklisted-words-command");
                if (punishmentCommand != null && !punishmentCommand.isEmpty()) {
                    String finalCommand = punishmentCommand.replace("{player}", player.getName());
                    SchedulerUtil.runGlobal(plugin, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), finalCommand));

                }
                return;
            }
        }
    }

    @EventHandler
    public void onSignChange(SignChangeEvent event) {
        Player player = event.getPlayer();
        List<String> blacklistedWords = plugin.getConfig().getStringList("blacklisted-words");

        for (int i = 0; i < event.lines().size(); i++) {
            String line = Objects.requireNonNull(event.line(1)).toString().toLowerCase();

            for (String word : blacklistedWords) {
                if (line.contains(word)) {
                    event.setCancelled(true);
                    player.sendMessage(Component.text("Your sign contains inappropriate language and was not placed.", NamedTextColor.RED));
                    logPunishment(player, "Sign Text", line);

                    // Run punishment command
                    String punishmentCommand = plugin.getConfig().getString("punishments.blacklisted-words-command");
                    if (punishmentCommand != null && !punishmentCommand.isEmpty()) {
                        String finalCommand = punishmentCommand.replace("{player}", player.getName());
                        SchedulerUtil.runGlobal(plugin, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), finalCommand));
                    }
                    return;
                }
            }
        }
    }

    
    private void checkForBlacklistedWords(AsyncChatEvent event, Player player, String message) {
        // Get blacklisted words from the config
        List<String> blacklistedWords = plugin.getConfig().getStringList("blacklisted-words");

        for (String word : blacklistedWords) {
            if (message.contains(word)) {
                event.setCancelled(true); // Cancel message

                // Log punishment to file
                logPunishment(player, "Blacklisted Word", message);

                // Fetch and execute the blacklisted word punishment command
                String punishmentCommand = plugin.getConfig().getString("punishments.blacklisted-words-command");
                if (punishmentCommand != null && !punishmentCommand.isEmpty()) {
                    String finalCommand = punishmentCommand.replace("{player}", player.getName());
                    SchedulerUtil.runGlobal(plugin, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), finalCommand));
                }
                return; // Exit after processing blacklisted word
            }
        }
    }
    private void checkForHelp(Player player, String message) {
        // Get help words from the config
        List<String> helpWords = plugin.getConfig().getStringList("help-words");
        
        String responseMessage = plugin.getConfig().getString("help-response");
        String[] wordsInMessage = message.split("\\s+");

        // Check if any word in the message matches a help word
        for (String word : wordsInMessage) {
            if (!(responseMessage == null) && !responseMessage.isEmpty() && helpWords.contains(word.toLowerCase())) { // Ensure case-insensitivity
                player.sendMessage(Component.text(responseMessage, NamedTextColor.AQUA));
                return; // Exit after sending the message
            }
        }
    }
 
  
    private void checkForSpam(AsyncChatEvent event, Player player, UUID playerUUID) {
        long currentTime = System.currentTimeMillis();
        int spamThreshold = plugin.getConfig().getInt("spam-threshold");
        int spamTimeWindow = plugin.getConfig().getInt("spam-time-window") * 1000; // Convert seconds to milliseconds

        // Check if the player has spoken recently
        if (lastMessageTime.containsKey(playerUUID) && (currentTime - lastMessageTime.get(playerUUID)) < spamTimeWindow) {
            // Increase message count if within the time window
            messageCount.put(playerUUID, messageCount.getOrDefault(playerUUID, 0) + 1);
        } else {
            // Reset message count if outside the time window
            messageCount.put(playerUUID, 1);
        }

        lastMessageTime.put(playerUUID, currentTime); // Update last message time

        // If message count exceeds threshold, consider it spam
        if (messageCount.get(playerUUID) > spamThreshold) {
            event.setCancelled(true); // Cancel the spam message

            // Log punishment to file
            logPunishment(player, "Spam", event.message().toString());

            // Fetch and execute the spam punishment command
            String spamCommand = plugin.getConfig().getString("punishments.spam-command");
            if (spamCommand != null && !spamCommand.isEmpty()) {
                String finalCommand = spamCommand.replace("{player}", player.getName());
                SchedulerUtil.runGlobal(plugin, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), finalCommand));
            }

            messageCount.put(playerUUID, 0); // Reset the spam count after punishment
        }
    }
    private void checkForExcessiveCaps(AsyncChatEvent event, Player player, String message) {
        int maxCapsAllowed = plugin.getConfig().getInt("caps-threshold"); // Get the caps threshold from the config
        long capsCount = message.chars().filter(Character::isUpperCase).count(); // Count uppercase letters in the message

        // Check if the caps count exceeds the threshold
        if (capsCount > maxCapsAllowed) {
            String modifiedMessage = message.toLowerCase(); // Convert the message to lowercase
            event.message(Component.text(modifiedMessage));// Update the event's message with the modified version

            // Check if notifications are enabled
            if (plugin.getConfig().getBoolean("caps-notification", true)) {
                // Notify the player about the modification with a default message
                SchedulerUtil.runForPlayer(plugin, player, () -> player.sendMessage(Component.text("Your message contained too many capital letters and was modified to lowercase.", NamedTextColor.YELLOW)));
            }
        }
    }

    private void logPunishment(Player player, String reason, String message) {
        File punishmentsFile = new File(plugin.getDataFolder(), "punishments.txt");
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(punishmentsFile, true))) {
            writer.write("Player: " + player.getName() + " | Reason: " + reason + " | Message: " + message);
            writer.newLine();
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to write to punishments.txt: " + e.getMessage());
        }
    }

}

