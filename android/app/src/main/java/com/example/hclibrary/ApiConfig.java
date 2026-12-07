package com.example.hclibrary;

import android.os.Build;

import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Resolves and caches the reachable backend base URL once per app session.
 * Tries {@link BuildConfig#BASE_URL} first, then falls back to the build machine's
 * LAN address ({@link BuildConfig#LAN_BASE_URL}, for physical devices on Wi-Fi)
 * and the Android emulator host alias ({@code http://10.0.2.2:<port>}).
 */
public final class ApiConfig {

    private static final String EMULATOR_HOST = "10.0.2.2";
    private static final String DEFAULT_EMULATOR_URL = "http://10.0.2.2:8080";
    private static final String PROBE_PATH = "/api/books/search";
    private static final int PROBE_CONNECT_TIMEOUT_MS = 1000;
    private static final int PROBE_READ_TIMEOUT_MS = 1500;

    private static final Object LOCK = new Object();
    private static volatile String resolvedBaseUrl;

    private ApiConfig() {
    }

    /**
     * Returns the resolved base URL (no trailing slash). Performs reachability
     * detection at most once per app session once a reachable server is found.
     * Must be called from a background thread.
     */
    public static String getBaseUrl() {
        String cached = resolvedBaseUrl;
        if (cached != null) {
            return cached;
        }

        synchronized (LOCK) {
            if (resolvedBaseUrl != null) {
                return resolvedBaseUrl;
            }

            List<String> candidates = buildCandidates();
            for (String candidate : candidates) {
                if (isReachable(candidate)) {
                    resolvedBaseUrl = candidate;
                    return resolvedBaseUrl;
                }
            }

            // None of the endpoints responded yet (e.g. backend not started); return the
            // primary candidate without caching so a subsequent request can resolve later.
            return candidates.isEmpty() ? DEFAULT_EMULATOR_URL : candidates.get(0);
        }
    }

    private static List<String> buildCandidates() {
        String primary = normalize(BuildConfig.BASE_URL);
        String lan = normalizeOptional(BuildConfig.LAN_BASE_URL);
        String emulator = buildEmulatorFallbackUrl(primary);

        Set<String> ordered = new LinkedHashSet<>();
        if (!primary.isEmpty()) {
            ordered.add(primary);
        }
        if (isEmulator()) {
            ordered.add(emulator);
            if (!lan.isEmpty()) {
                ordered.add(lan);
            }
        } else {
            if (!lan.isEmpty()) {
                ordered.add(lan);
            }
            ordered.add(emulator);
        }
        return new ArrayList<>(ordered);
    }

    private static boolean isEmulator() {
        String fingerprint = Build.FINGERPRINT != null ? Build.FINGERPRINT.toLowerCase(Locale.ROOT) : "";
        String model = Build.MODEL != null ? Build.MODEL.toLowerCase(Locale.ROOT) : "";
        String product = Build.PRODUCT != null ? Build.PRODUCT.toLowerCase(Locale.ROOT) : "";
        return fingerprint.startsWith("generic")
                || fingerprint.contains("emulator")
                || model.contains("emulator")
                || model.contains("android sdk built for")
                || product.contains("sdk_gphone")
                || product.contains("emulator");
    }

    private static String normalize(String url) {
        String normalized = normalizeOptional(url);
        return normalized.isEmpty() ? DEFAULT_EMULATOR_URL : normalized;
    }

    private static String normalizeOptional(String url) {
        if (url == null) {
            return "";
        }
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static String buildEmulatorFallbackUrl(String primaryUrl) {
        try {
            URI uri = URI.create(primaryUrl);
            String scheme = uri.getScheme() != null ? uri.getScheme() : "http";
            int port = uri.getPort();
            if (port > 0) {
                return scheme + "://" + EMULATOR_HOST + ":" + port;
            }
        } catch (Exception ignored) {
        }
        return DEFAULT_EMULATOR_URL;
    }

    private static boolean isReachable(String baseUrl) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(baseUrl + PROBE_PATH);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(PROBE_CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(PROBE_READ_TIMEOUT_MS);
            int code = conn.getResponseCode();
            return code >= 200 && code < 500;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}
