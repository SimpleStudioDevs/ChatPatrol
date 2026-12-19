package com.simplesetupmc.chatpatrol.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;

public class DiscordWebhook {

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final String url;
    private String content;
    private String username;
    private String avatarUrl;
    private final List<String> allowedUsers = new ArrayList<>();
    private final List<String> allowedRoles = new ArrayList<>();
    private boolean allowEveryone = false;
    private final List<Embed> embeds = new ArrayList<>();

    private DiscordWebhook(String url) {
        this.url = url;
    }

    public static DiscordWebhook to(String url) {
        return new DiscordWebhook(url);
    }

    public DiscordWebhook content(String content) {
        this.content = content;
        return this;
    }

    public DiscordWebhook username(String username) {
        this.username = username;
        return this;
    }

    public DiscordWebhook avatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
        return this;
    }

    public DiscordWebhook allowUsers(Collection<String> userIds) {
        allowedUsers.addAll(userIds);
        return this;
    }

    public DiscordWebhook allowRoles(Collection<String> roleIds) {
        allowedRoles.addAll(roleIds);
        return this;
    }

    public DiscordWebhook allowEveryone(boolean allow) {
        this.allowEveryone = allow;
        return this;
    }

    public DiscordWebhook pingUsers(Collection<String> userIds) {
        List<String> valid = validIds(userIds);
        allowedUsers.addAll(valid);
        String mentions = String.join(" ", valid.stream().map(DiscordWebhook::userMention).toList());
        content = content == null || content.isBlank() ? mentions : mentions + " " + content;
        return this;
    }

    public DiscordWebhook embed(Embed embed) {
        embeds.add(embed);
        return this;
    }

    public String toJson() {
        JsonObject root = new JsonObject();
        if (content != null) root.addProperty("content", content);
        if (username != null) root.addProperty("username", username);
        if (avatarUrl != null) root.addProperty("avatar_url", avatarUrl);

        JsonObject mentions = new JsonObject();
        JsonArray parse = new JsonArray();
        if (allowEveryone) parse.add("everyone");
        mentions.add("parse", parse);
        mentions.add("users", toArray(allowedUsers));
        mentions.add("roles", toArray(allowedRoles));
        root.add("allowed_mentions", mentions);

        if (!embeds.isEmpty()) {
            JsonArray array = new JsonArray();
            embeds.forEach(e -> array.add(e.toJson()));
            root.add("embeds", array);
        }
        return root.toString();
    }

    public CompletableFuture<Boolean> send(Logger logger, String prefix) {
        if (url == null || url.isBlank()) {
            logger.warning(prefix + " No webhook url configured, skipping Discord message.");
            return CompletableFuture.completedFuture(false);
        }

        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(toJson()))
                    .build();
        } catch (IllegalArgumentException e) {
            logger.severe(prefix + " Invalid webhook url: " + e.getMessage());
            return CompletableFuture.completedFuture(false);
        }

        return HTTP_CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .handle((response, error) -> {
                    if (error != null) {
                        logger.severe(prefix + " Failed to send Discord webhook: " + error);
                        return false;
                    }
                    if (response.statusCode() / 100 != 2) {
                        logger.severe(prefix + " Discord webhook returned " + response.statusCode() + ": " + response.body());
                        return false;
                    }
                    return true;
                });
    }

    public static String userMention(String userId) {
        return "<@" + userId + ">";
    }

    public static String roleMention(String roleId) {
        return "<@&" + roleId + ">";
    }

    public static String timestamp(Instant instant, char style) {
        return "<t:" + instant.getEpochSecond() + ":" + style + ">";
    }

    public static List<String> validIds(Collection<String> ids) {
        return ids.stream()
                .map(String::trim)
                .filter(id -> id.matches("\\d+"))
                .toList();
    }

    private static JsonArray toArray(List<String> values) {
        JsonArray array = new JsonArray();
        values.forEach(array::add);
        return array;
    }

    public static class Embed {
        private String title;
        private String description;
        private String url;
        private Integer color;
        private String authorName;
        private String authorUrl;
        private String authorIconUrl;
        private String footerText;
        private String footerIconUrl;
        private String thumbnailUrl;
        private String imageUrl;
        private Instant timestamp;
        private final JsonArray fields = new JsonArray();

        public Embed title(String title) {
            this.title = title;
            return this;
        }

        public Embed description(String description) {
            this.description = description;
            return this;
        }

        public Embed url(String url) {
            this.url = url;
            return this;
        }

        public Embed color(int rgb) {
            this.color = rgb;
            return this;
        }

        public Embed author(String name, String url, String iconUrl) {
            this.authorName = name;
            this.authorUrl = url;
            this.authorIconUrl = iconUrl;
            return this;
        }

        public Embed footer(String text, String iconUrl) {
            this.footerText = text;
            this.footerIconUrl = iconUrl;
            return this;
        }

        public Embed thumbnail(String url) {
            this.thumbnailUrl = url;
            return this;
        }

        public Embed image(String url) {
            this.imageUrl = url;
            return this;
        }

        public Embed timestamp(Instant timestamp) {
            this.timestamp = timestamp;
            return this;
        }

        public Embed field(String name, String value, boolean inline) {
            JsonObject field = new JsonObject();
            field.addProperty("name", name);
            field.addProperty("value", value);
            field.addProperty("inline", inline);
            fields.add(field);
            return this;
        }

        private JsonObject toJson() {
            JsonObject obj = new JsonObject();
            if (title != null) obj.addProperty("title", title);
            if (description != null) obj.addProperty("description", description);
            if (url != null) obj.addProperty("url", url);
            if (color != null) obj.addProperty("color", color);
            if (authorName != null) {
                JsonObject author = new JsonObject();
                author.addProperty("name", authorName);
                if (authorUrl != null) author.addProperty("url", authorUrl);
                if (authorIconUrl != null) author.addProperty("icon_url", authorIconUrl);
                obj.add("author", author);
            }
            if (footerText != null) {
                JsonObject footer = new JsonObject();
                footer.addProperty("text", footerText);
                if (footerIconUrl != null) footer.addProperty("icon_url", footerIconUrl);
                obj.add("footer", footer);
            }
            if (thumbnailUrl != null) {
                JsonObject thumbnail = new JsonObject();
                thumbnail.addProperty("url", thumbnailUrl);
                obj.add("thumbnail", thumbnail);
            }
            if (imageUrl != null) {
                JsonObject image = new JsonObject();
                image.addProperty("url", imageUrl);
                obj.add("image", image);
            }
            if (timestamp != null) obj.addProperty("timestamp", timestamp.toString());
            if (!fields.isEmpty()) obj.add("fields", fields);
            return obj;
        }
    }
}
