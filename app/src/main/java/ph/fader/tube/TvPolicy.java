package ph.fader.tube;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URLEncoder;
import java.util.Locale;

/** Only the top-level TV page is navigable. Playback assets come from several CDNs. */
final class TvPolicy {
    static final String ORIGIN = "https://www.youtube.com";
    static final String HOME = ORIGIN + "/tv";
    static final String SEARCH = HOME + "#/search";
    static final String GOOGLE_SEARCH = "com.google.android.gms.actions.SEARCH_ACTION";
    private static final String[] AD_HOSTS = {
            "doubleclick.net", "doubleclick.com", "googlesyndication.com",
            "googleadservices.com", "googletagservices.com", "ads.youtube.com"
    };

    /** Only a plain query can cross into the TV page. Never interpret voice text as a URL. */
    static String searchPage(String query) {
        if (query == null || query.length() > 512) return null;
        String text = query.trim();
        if (text.isEmpty()) return null;
        try {
            return SEARCH + "?q=" + URLEncoder.encode(text, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException impossible) {
            throw new AssertionError(impossible);
        }
    }

    static boolean allowedPage(String address) {
        if (address == null) return false;
        try {
            URI uri = URI.create(address);
            if (!"https".equals(uri.getScheme()) || !"www.youtube.com".equals(uri.getRawAuthority())) {
                return false;
            }
            return "/tv".equals(uri.getRawPath()) || "/tv/".equals(uri.getRawPath());
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static boolean isAd(String host, String path) {
        if (host == null) return false;
        host = host.toLowerCase(Locale.ROOT);
        for (String domain : AD_HOSTS) {
            if (host.equals(domain) || host.endsWith("." + domain)) return true;
        }
        if (!"www.youtube.com".equals(host) || path == null) return false;
        return path.startsWith("/pagead/") || path.startsWith("/api/stats/ads")
                || path.startsWith("/ptracking/ads/") || path.equals("/youtubei/v1/get_midroll_info");
    }

    static String televisionAgent(String defaultAgent) {
        // Retain the engine version for feature negotiation, but ask for the TV layout.
        String version = "120.0.0.0";
        for (String field : defaultAgent.split(" ")) {
            if (field.matches("Chrome/[0-9.]+")) version = field.substring(7);
        }
        return "Mozilla/5.0 (SMART-TV; Linux; Android TV; FaderTube 1.0) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/" + version + " TV Safari/537.36";
    }
}
