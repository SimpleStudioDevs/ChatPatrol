package com.simplesetupmc.chatpatrol.managers;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public final class RemoteListManager {

    private static final Pattern GITHUB_BLOB = Pattern.compile("^https?://github\\.com/([^/]+)/([^/]+)/blob/(.+)$");

    private final Logger logger;
    private final String prefix;
    private final File cacheDir;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    private ScheduledExecutorService executor;
    private volatile int generation;
    private volatile boolean enabled;
    private volatile List<String> urls = List.of();
    private volatile List<String> words = List.of();
    private volatile List<Pattern> patterns = List.of();

    private record Entry(String body, List<String> words, List<Pattern> patterns) {}

    public RemoteListManager(Logger logger, String prefix, File cacheDir) {
        this.logger = logger;
        this.prefix = prefix;
        this.cacheDir = cacheDir;
    }

    public synchronized void configure(boolean enabled, List<String> rawUrls, int refreshMinutes) {
        stopExecutor();
        entries.clear();
        this.enabled = enabled;

        List<String> resolved = rawUrls.stream()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(RemoteListManager::toRawUrl)
                .distinct()
                .toList();

        if (!enabled || resolved.isEmpty()) {
            urls = List.of();
            rebuild();
            return;
        }

        urls = resolved;
        for (String url : resolved) {
            loadCache(url);
        }
        rebuild();

        int gen = generation;
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "ChatPatrol-RemoteLists");
            thread.setDaemon(true);
            return thread;
        });
        executor.scheduleWithFixedDelay(() -> fetchAll(gen), 0, Math.max(1, refreshMinutes), TimeUnit.MINUTES);
    }

    public synchronized void shutdown() {
        stopExecutor();
    }

    public List<String> getWords() {
        return words;
    }

    public List<Pattern> getPatterns() {
        return patterns;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getConfiguredCount() {
        return urls.size();
    }

    public int getLoadedCount() {
        return entries.size();
    }

    public static List<Pattern> compilePatterns(List<String> regexes, Logger logger, String source) {
        List<Pattern> compiled = new ArrayList<>();
        for (String regex : regexes) {
            try {
                compiled.add(Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
            } catch (PatternSyntaxException e) {
                logger.warning(source + ": invalid pattern '" + regex + "': " + e.getDescription());
            }
        }
        return List.copyOf(compiled);
    }

    private void stopExecutor() {
        generation++;
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    private void fetchAll(int gen) {
        for (String url : urls) {
            if (gen != generation) return;
            fetch(url, gen);
        }
    }

    private void fetch(String url, int gen) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("Cache-Control", "no-cache")
                    .GET()
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() / 100 != 2) {
                logger.warning(prefix + " Remote list " + url + " returned HTTP " + response.statusCode() + ", keeping previous copy.");
                return;
            }

            String body = response.body();
            Entry existing = entries.get(url);
            if (existing != null && existing.body().equals(body)) return;

            Entry entry = parse(url, body);
            if (entry == null) return;

            synchronized (this) {
                if (gen != generation) return;
                entries.put(url, entry);
                rebuild();
            }
            writeCache(url, body);
            logger.info(prefix + " Loaded " + entry.words().size() + " words and " + entry.patterns().size() + " patterns from " + url);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            String reason = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            logger.warning(prefix + " Failed to fetch remote list " + url + ": " + reason + ", keeping previous copy.");
        }
    }

    private Entry parse(String url, String body) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(body);
        } catch (InvalidConfigurationException e) {
            logger.warning(prefix + " Remote list " + url + " is not valid YAML, keeping previous copy: " + e.getMessage());
            return null;
        }

        List<String> remoteWords = yaml.getStringList("BLACKLISTED-WORDS");
        List<String> remoteRegexes = yaml.getStringList("BLACKLISTED-PATTERNS");
        if (remoteWords.isEmpty() && remoteRegexes.isEmpty()) {
            logger.warning(prefix + " Remote list " + url + " has no BLACKLISTED-WORDS or BLACKLISTED-PATTERNS, keeping previous copy.");
            return null;
        }

        return new Entry(body, List.copyOf(remoteWords), compilePatterns(remoteRegexes, logger, prefix + " Remote list " + url));
    }

    private void rebuild() {
        Set<String> mergedWords = new LinkedHashSet<>();
        Map<String, Pattern> mergedPatterns = new LinkedHashMap<>();
        for (String url : urls) {
            Entry entry = entries.get(url);
            if (entry == null) continue;
            mergedWords.addAll(entry.words());
            for (Pattern pattern : entry.patterns()) {
                mergedPatterns.putIfAbsent(pattern.pattern(), pattern);
            }
        }
        words = List.copyOf(mergedWords);
        patterns = List.copyOf(mergedPatterns.values());
    }

    private File cacheFile(String url) {
        return new File(cacheDir, Integer.toHexString(url.hashCode()) + ".yml");
    }

    private void loadCache(String url) {
        File file = cacheFile(url);
        if (!file.isFile()) return;
        try {
            Entry entry = parse(url, Files.readString(file.toPath(), StandardCharsets.UTF_8));
            if (entry != null) entries.put(url, entry);
        } catch (IOException e) {
            logger.warning(prefix + " Failed to read cached remote list for " + url + ": " + e.getMessage());
        }
    }

    private void writeCache(String url, String body) {
        try {
            Files.createDirectories(cacheDir.toPath());
            Files.writeString(cacheFile(url).toPath(), body, StandardCharsets.UTF_8);
        } catch (IOException e) {
            logger.warning(prefix + " Failed to cache remote list " + url + ": " + e.getMessage());
        }
    }

    private static String toRawUrl(String url) {
        Matcher matcher = GITHUB_BLOB.matcher(url);
        if (matcher.matches()) {
            return "https://raw.githubusercontent.com/" + matcher.group(1) + "/" + matcher.group(2) + "/" + matcher.group(3);
        }
        return url;
    }
}
