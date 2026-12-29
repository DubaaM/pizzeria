package sk.ukf.pizzeria.service;

import java.net.URI;
import java.util.Arrays;

final class PizzaImagePath {
    private PizzaImagePath() {}

    static String normalize(String value) {
        if (value == null || value.isBlank()) return null;
        String path = value.strip().replace(" ", "%20");
        try {
            URI uri = URI.create(path);
            if (uri.isAbsolute()) {
                if (("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                        && uri.getHost() != null && uri.getUserInfo() == null && !path.contains("\\")) {
                    return path;
                }
                return null;
            }
            if (uri.getRawAuthority() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || path.contains("\\") || path.startsWith("//")
                    || Arrays.asList(uri.getPath().split("/")).contains("..") || !uri.normalize().equals(uri)) {
                return null;
            }
            return path.startsWith("/") ? path : "/" + path;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
