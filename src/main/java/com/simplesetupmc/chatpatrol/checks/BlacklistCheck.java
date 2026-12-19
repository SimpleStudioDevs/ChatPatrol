package com.simplesetupmc.chatpatrol.checks;

import com.simplesetupmc.chatpatrol.MainClass;
import com.simplesetupmc.chatpatrol.managers.ConfigManager;
import com.simplesetupmc.chatpatrol.managers.LogManager;
import com.simplesetupmc.chatpatrol.managers.PunishmentManager;
import org.bukkit.entity.Player;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerEditBookEvent;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BlacklistCheck {

    private final ConfigManager configManager;
    private final LogManager logManager;
    private final PunishmentManager punishmentManager;

    public BlacklistCheck(MainClass plugin) {
        this.configManager = plugin.getConfigManager();
        this.logManager = new LogManager(plugin);
        this.punishmentManager = new PunishmentManager(plugin);
    }

    public boolean handleChat(AsyncPlayerChatEvent event, Player player, String message) {
        if (!containsBlacklistedWord(message)) return false;
        event.setCancelled(true);
        logManager.logPunishment(player, "Blacklisted Word", message);
        punishmentManager.executeCommand(configManager.getBlacklistedWordsCommand(), player);
        return true;
    }

    public boolean handleBook(PlayerEditBookEvent event, Player player, String message) {
        if (!containsBlacklistedWord(message)) return false;
        event.setCancelled(true);
        logManager.logPunishment(player, "Blacklisted Word In Book", message);
        punishmentManager.executeCommand(configManager.getBlacklistedWordsCommand(), player);
        return true;
    }

    public boolean containsBlacklistedWord(String text) {
        return findTrigger(text) != null;
    }

    public Trigger findTrigger(String text) {
        String lowered = text.toLowerCase();
        for (String word : configManager.getBlacklistedWords()) {
            String w = word.toLowerCase();
            if (lowered.contains(w)) {
                return new Trigger("word", word, w, lowered);
            }
        }
        List<Pattern> patterns = configManager.getBlacklistedPatterns();
        if (patterns.isEmpty()) return null;
        for (String variant : TextNormalizer.variants(text)) {
            for (Pattern pattern : patterns) {
                Matcher matcher = pattern.matcher(variant);
                if (matcher.find()) {
                    return new Trigger("pattern", pattern.pattern(), matcher.group(), variant);
                }
            }
        }
        String normalized = TextNormalizer.normalize(text);
        for (Pattern pattern : patterns) {
            String split = TextNormalizer.findSplitMatch(normalized, pattern);
            if (split != null) {
                return new Trigger("pattern (split across words)", pattern.pattern(), split, normalized);
            }
        }
        return null;
    }

    public record Trigger(String type, String entry, String matched, String checkedText) {}
}
