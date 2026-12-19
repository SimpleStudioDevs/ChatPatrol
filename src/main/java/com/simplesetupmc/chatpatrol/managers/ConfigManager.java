package com.simplesetupmc.chatpatrol.managers;

import com.simplesetupmc.chatpatrol.MainClass;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public class ConfigManager {

    private final MainClass plugin;
    private final RemoteListManager remoteLists;
    private volatile List<Pattern> blacklistedPatterns = List.of();

    public ConfigManager(MainClass plugin) {
        this.plugin = plugin;
        this.remoteLists = new RemoteListManager(plugin.getLogger(), "[RemoteLists]", new File(plugin.getDataFolder(), "remote-cache"));
    }

    public void load() {
        plugin.saveDefaultConfig();
        migrateAndUpdateConfig();
        compilePatterns();
    }

    public void reload() {
        plugin.reloadConfig();
        migrateAndUpdateConfig();
        compilePatterns();
    }

    private void compilePatterns() {
        FileConfiguration config = plugin.getConfig();
        blacklistedPatterns = RemoteListManager.compilePatterns(
                config.getStringList("BLACKLISTED-PATTERNS"), plugin.getLogger(), "BLACKLISTED-PATTERNS");
        remoteLists.configure(
                config.getBoolean("REMOTE-LISTS.ENABLED", false),
                config.getStringList("REMOTE-LISTS.URLS"),
                config.getInt("REMOTE-LISTS.REFRESH-MINUTES", 30));
    }

    public void shutdown() {
        remoteLists.shutdown();
    }

    public RemoteListManager getRemoteLists() {
        return remoteLists;
    }

    private void migrateAndUpdateConfig() {
        FileConfiguration config = plugin.getConfig();

        // WORD FILTER
        migrateBoolean(config, "enable-word-filter", "ENABLE-WORD-FILTER", true);
        migrateStringList(config, "blacklisted-words", "BLACKLISTED-WORDS", defaultBlacklistedWords());
        if (!config.contains("BLACKLISTED-PATTERNS")) {
            config.set("BLACKLISTED-PATTERNS", new ArrayList<String>());
        }
        if (!config.contains("WEBHOOK-URL")) {
            config.set("WEBHOOK-URL", "");
        }
        if (!config.contains("REMOTE-LISTS.ENABLED")) {
            config.set("REMOTE-LISTS.ENABLED", false);
        }
        if (!config.contains("REMOTE-LISTS.REFRESH-MINUTES")) {
            config.set("REMOTE-LISTS.REFRESH-MINUTES", 30);
        }
        if (!config.contains("REMOTE-LISTS.URLS")) {
            config.set("REMOTE-LISTS.URLS", new ArrayList<String>());
        }

        // SPAM FILTER
        migrateBoolean(config, "enable-spam-filter", "ENABLE-SPAM-FILTER", true);
        migrateInt(config, "spam-threshold", "SPAM-THRESHOLD", 3);
        migrateInt(config, "spam-time-window", "SPAM-TIME-WINDOW", 10);

        // CAPS FILTER
        migrateBoolean(config, "enable-caps-filter", "ENABLE-CAPS-FILTER", true);
        migrateInt(config, "caps-threshold", "CAPS-THRESHOLD", 3);
        migrateBoolean(config, "caps-notification", "CAPS-NOTIFICATION", true);

        // PUNISHMENTS
        migrateString(config,
                "punishments.blacklisted-words-command",
                "PUNISHMENTS.BLACKLISTED-WORDS-COMMAND",
                "ban {player} You were banned for using inappropriate language!");

        migrateString(config,
                "punishments.spam-command",
                "PUNISHMENTS.SPAM-COMMAND",
                "kick {player} You were kicked for spamming!");

        // Remove old help paths if they existed from older versions
        if (config.contains("enable-help-reply")) {
            config.set("enable-help-reply", null);
        }
        if (config.contains("help-response")) {
            config.set("help-response", null);
        }
        if (config.contains("help-words")) {
            config.set("help-words", null);
        }
        if (config.contains("ENABLE-HELP-REPLY")) {
            config.set("ENABLE-HELP-REPLY", null);
        }
        if (config.contains("HELP-RESPONSE")) {
            config.set("HELP-RESPONSE", null);
        }
        if (config.contains("HELP-WORDS")) {
            config.set("HELP-WORDS", null);
        }

        plugin.saveConfig();
    }

    private void migrateBoolean(FileConfiguration config, String oldPath, String newPath, boolean defaultValue) {
        if (!config.contains(newPath)) {
            if (config.contains(oldPath)) {
                config.set(newPath, config.getBoolean(oldPath));
            } else {
                config.set(newPath, defaultValue);
            }
        }
        if (config.contains(oldPath)) {
            config.set(oldPath, null);
        }
    }

    private void migrateInt(FileConfiguration config, String oldPath, String newPath, int defaultValue) {
        if (!config.contains(newPath)) {
            if (config.contains(oldPath)) {
                config.set(newPath, config.getInt(oldPath));
            } else {
                config.set(newPath, defaultValue);
            }
        }
        if (config.contains(oldPath)) {
            config.set(oldPath, null);
        }
    }

    private void migrateString(FileConfiguration config, String oldPath, String newPath, String defaultValue) {
        if (!config.contains(newPath)) {
            if (config.contains(oldPath)) {
                config.set(newPath, config.getString(oldPath));
            } else {
                config.set(newPath, defaultValue);
            }
        }
        if (config.contains(oldPath)) {
            config.set(oldPath, null);
        }
    }

    private void migrateStringList(FileConfiguration config, String oldPath, String newPath, List<String> defaultValue) {
        if (!config.contains(newPath)) {
            if (config.contains(oldPath)) {
                config.set(newPath, config.getStringList(oldPath));
            } else {
                config.set(newPath, defaultValue);
            }
        }
        if (config.contains(oldPath)) {
            config.set(oldPath, null);
        }
    }

    private List<String> defaultBlacklistedWords() {
        List<String> list = new ArrayList<>();
        list.add("badword1");
        list.add("badword2");
        return list;
    }

    public boolean isWordFilterEnabled() {
        return plugin.getConfig().getBoolean("ENABLE-WORD-FILTER", true);
    }

    public List<String> getBlacklistedWords() {
        List<String> remote = remoteLists.getWords();
        List<String> local = plugin.getConfig().getStringList("BLACKLISTED-WORDS");
        if (remote.isEmpty()) return local;
        List<String> merged = new ArrayList<>(local.size() + remote.size());
        merged.addAll(local);
        merged.addAll(remote);
        return merged;
    }

    public List<Pattern> getBlacklistedPatterns() {
        List<Pattern> remote = remoteLists.getPatterns();
        List<Pattern> local = blacklistedPatterns;
        if (remote.isEmpty()) return local;
        List<Pattern> merged = new ArrayList<>(local.size() + remote.size());
        merged.addAll(local);
        merged.addAll(remote);
        return merged;
    }

    public String getWebhookURL() {
        return plugin.getConfig().getString("WEBHOOK-URL", "");
    }

    public boolean isSpamFilterEnabled() {
        return plugin.getConfig().getBoolean("ENABLE-SPAM-FILTER", true);
    }

    public int getSpamThreshold() {
        return plugin.getConfig().getInt("SPAM-THRESHOLD", 3);
    }

    public int getSpamTimeWindowSeconds() {
        return plugin.getConfig().getInt("SPAM-TIME-WINDOW", 10);
    }

    public boolean isCapsFilterEnabled() {
        return plugin.getConfig().getBoolean("ENABLE-CAPS-FILTER", true);
    }

    public int getCapsThreshold() {
        return plugin.getConfig().getInt("CAPS-THRESHOLD", 3);
    }

    public boolean isCapsNotificationEnabled() {
        return plugin.getConfig().getBoolean("CAPS-NOTIFICATION", true);
    }

    public String getBlacklistedWordsCommand() {
        return plugin.getConfig().getString(
                "PUNISHMENTS.BLACKLISTED-WORDS-COMMAND",
                "ban {player} You were banned for using inappropriate language!"
        );
    }

    public String getSpamCommand() {
        return plugin.getConfig().getString(
                "PUNISHMENTS.SPAM-COMMAND",
                "kick {player} You were kicked for spamming!"
        );
    }
}