package tr.com.drebrowser;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/** Bounded activity-recreation snapshot. No cookies, passwords or page bodies. */
final class TabState {
    static final int MAX_TABS = 24;
    static final int MAX_URL_LENGTH = 2048;
    static final String BLANK = "about:blank";
    final List<String> urls;
    final int selected;
    TabState(List<String> source, int selected) {
        ArrayList<String> result = new ArrayList<>();
        if (source != null) {
            for (String url : source) {
                if (result.size() == MAX_TABS) break;
                result.add(safeUrl(url));
            }
        }
        if (result.isEmpty()) result.add(BLANK);
        this.urls = java.util.Collections.unmodifiableList(result);
        this.selected = Math.max(0, Math.min(selected, result.size() - 1));
    }
    static String safeUrl(String url) {
        if (url == null || url.length() > MAX_URL_LENGTH) return BLANK;
        if (BLANK.equals(url)) return BLANK;
        try {
            URI uri = new URI(url);
            if (("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getRawUserInfo() == null) return url;
        } catch (Exception ignored) { }
        return BLANK;
    }
    static boolean compact(int widthDp) { return widthDp < 600; }
}
