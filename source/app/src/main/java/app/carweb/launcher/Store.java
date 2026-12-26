// Originally written by Pankaj Sharma - https://theencryptedone.com
package app.carweb.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** History, bookmarks and the choices made for each site. Kept only on this phone. */
class Store {

    record Page(String url, String title) {}

    static final String HISTORY = "history";
    static final String BOOKMARKS = "bookmarks";
    private static final int MAX_PAGES = 200;
    private static final String PERMISSION = "permission|";
    private static final String DESKTOP = "desktopSites";
    private static final String TERMS = "acceptedTerms";
    private static final int TERMS_VERSION = 1; // raise this to show changed terms again

    /** Video sites that open as on a computer until the user removes them from the list. */
    private static final Set<String> DESKTOP_DEFAULTS = Set.of(
            "youtube.com", "netflix.com", "primevideo.com", "hotstar.com", "disneyplus.com",
            "tv.apple.com", "twitch.tv", "kick.com", "vimeo.com", "dailymotion.com",
            // India
            "sonyliv.com", "zee5.com", "mxplayer.in", "jiocinema.com", "sunnxt.com", "aha.video",
            "hoichoi.tv", "erosnow.com", "lionsgateplay.com", "fancode.com", "airtelxstream.in",
            "tataplaybinge.com",
            // Elsewhere
            "hulu.com", "hbomax.com", "max.com", "peacocktv.com", "paramountplus.com",
            "discoveryplus.com", "discoveryplus.in", "crunchyroll.com", "viki.com", "mubi.com", "dazn.com",
            "tubitv.com", "tubi.tv", "pluto.tv", "plex.tv");

    private final SharedPreferences prefs;

    Store(Context context) {
        prefs = context.getSharedPreferences("carweb", Context.MODE_PRIVATE);
    }

    boolean termsAccepted() {
        return prefs.getInt(TERMS, 0) >= TERMS_VERSION;
    }

    void acceptTerms() {
        prefs.edit().putInt(TERMS, TERMS_VERSION).apply();
    }

    /** Newest first. */
    List<Page> pages(String list) {
        List<Page> pages = new ArrayList<>();
        try {
            JSONArray saved = new JSONArray(prefs.getString(list, "[]"));
            for (int i = 0; i < saved.length(); i++) {
                JSONArray page = saved.getJSONArray(i);
                pages.add(new Page(page.getString(0), page.getString(1)));
            }
        } catch (JSONException e) {
            // Unreadable list: start again with an empty one.
        }
        return pages;
    }

    /** Puts the page at the top. A page is listed once, at its latest visit. */
    void add(String list, String url, String title) {
        List<Page> pages = pages(list);
        pages.removeIf(p -> p.url().equals(url));
        pages.add(0, new Page(url, title == null || title.isEmpty() ? url : title));
        save(list, pages.subList(0, Math.min(pages.size(), MAX_PAGES)));
    }

    /** The title arrives after the visit is recorded. */
    void setLatestTitle(String url, String title) {
        List<Page> pages = pages(HISTORY);
        if (pages.isEmpty() || !pages.get(0).url().equals(url)) return;
        pages.set(0, new Page(url, title));
        save(HISTORY, pages);
    }

    void remove(String list, String url) {
        List<Page> pages = pages(list);
        pages.removeIf(p -> p.url().equals(url));
        save(list, pages);
    }

    boolean contains(String list, String url) {
        return pages(list).stream().anyMatch(p -> p.url().equals(url));
    }

    void clear(String list) {
        prefs.edit().remove(list).apply();
    }

    private void save(String list, List<Page> pages) {
        JSONArray saved = new JSONArray();
        for (Page page : pages) saved.put(new JSONArray().put(page.url()).put(page.title()));
        prefs.edit().putString(list, saved.toString()).apply();
    }

    /** Sites that always open as on a computer. */
    Set<String> desktopSites() {
        return new TreeSet<>(prefs.getStringSet(DESKTOP, DESKTOP_DEFAULTS));
    }

    void setDesktopSite(String site, boolean on) {
        Set<String> sites = desktopSites();
        if (on) sites.add(site);
        else sites.remove(site);
        prefs.edit().putStringSet(DESKTOP, sites).apply();
    }

    /** The listed site that covers this host, or null. "example.com" covers "tv.example.com". */
    String desktopSiteFor(String host) {
        for (String site : desktopSites()) {
            if (host.equals(site) || host.endsWith("." + site)) return site;
        }
        return null;
    }

    /** The saved answer for a site, or null if it has not been asked. */
    Boolean permission(Uri site, String kind) {
        String key = permissionKey(site, kind);
        return prefs.contains(key) ? prefs.getBoolean(key, false) : null;
    }

    void setPermission(Uri site, String kind, boolean allowed) {
        prefs.edit().putBoolean(permissionKey(site, kind), allowed).apply();
    }

    void clearPermissions() {
        SharedPreferences.Editor editor = prefs.edit();
        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith(PERMISSION)) editor.remove(key);
        }
        editor.apply();
    }

    private static String permissionKey(Uri site, String kind) {
        return PERMISSION + site.getScheme() + "://" + site.getAuthority() + "|" + kind;
    }
}
