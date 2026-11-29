package com.example.help_bridge.fundraising.request;

import java.net.URI;

public final class DocumentUrl {

    private DocumentUrl() {
    }

    public static boolean isSafeWebUrl(String url) {
        if (url == null) return false;
        try {
            URI uri = URI.create(url.trim());
            return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
