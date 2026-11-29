package com.example.help_bridge.users.registration.service;

import com.example.help_bridge.users.registration.exception.InvalidSocialLinksException;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Turns a free-text field (one link per line) into the name -> URL map stored on the fund. */
public final class SocialLinksParser {

    private SocialLinksParser() {}

    public static Map<String, String> parse(String text) {
        Map<String, String> links = new LinkedHashMap<>();
        if (text == null || text.isBlank()) {
            return links;
        }
        for (String raw : text.split("[\\r\\n,;]+")) {
            String url = raw.trim();
            if (url.isEmpty()) continue;
            if (!url.matches("^https?://\\S+$")) {
                throw new InvalidSocialLinksException("Кожне посилання має починатися з http:// або https://: " + url);
            }
            links.putIfAbsent(uniqueName(links, hostName(url)), url);
        }
        return links;
    }

    private static String hostName(String url) {
        try {
            String host = URI.create(url).getHost();
            if (host == null) throw new IllegalArgumentException();
            String[] parts = host.toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "").split("\\.");
            return parts.length > 1 ? parts[parts.length - 2] : parts[0];
        } catch (IllegalArgumentException e) {
            throw new InvalidSocialLinksException("Некоректне посилання: " + url);
        }
    }

    private static String uniqueName(Map<String, String> links, String base) {
        String name = base;
        for (int i = 2; links.containsKey(name); i++) {
            name = base + i;
        }
        return name;
    }
}
