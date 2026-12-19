package com.simplesetupmc.chatpatrol.managers;

import com.simplesetupmc.chatpatrol.MainClass;
import com.simplesetupmc.chatpatrol.util.DiscordWebhook;
import org.bukkit.entity.Player;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;

public class LogManager {

    private final MainClass plugin;

    public LogManager(MainClass plugin) {
        this.plugin = plugin;
    }

    public void logPunishment(Player player, String reason, String message) {
        File punishmentsFile = new File(plugin.getDataFolder(), "punishments.txt");

        String line = "Player: " + player.getName() + " | Reason: " + reason + " | Message: " + message;

        try (BufferedWriter writer = new BufferedWriter(new FileWriter(punishmentsFile, true))) {
            writer.write(line);
            writer.newLine();
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to write to punishments.txt: " + e.getMessage());
        }

        String webhookUrl = plugin.getConfigManager().getWebhookURL();
        if (webhookUrl != null && !webhookUrl.isBlank()) {
            DiscordWebhook.to(webhookUrl)
                    .content(line)
                    .send(plugin.getLogger(), "[ChatPatrol]");
        }
    }
}