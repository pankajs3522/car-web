// Originally written by Pankaj Sharma - https://theencryptedone.com
package app.carweb.launcher;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebBackForwardList;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** A small browser: the tile page (assets/home.html), websites in tabs, and lists of pages. */
public class MainActivity extends Activity implements CarTyping.Host {

    private static final String HOME = "file:///android_asset/home.html";

    /**
     * Car screens are often only 480p, so higher video quality just wastes data and heat. Picks
     * 720p (or the best below it) once per video, so another quality can still be chosen by hand.
     */
    private static final String YOUTUBE_QUALITY_JS = """
            (function () {
              if (window.carWebQuality) return;
              window.carWebQuality = true;
              var wanted = ['hd720', 'large', 'medium', 'small', 'tiny'], doneFor = null;
              setInterval(function () {
                try {
                  var player = document.getElementById('movie_player');
                  if (!player || !player.getAvailableQualityLevels) return;
                  var video = player.getVideoData().video_id;
                  if (!video || video === doneFor) return;
                  var levels = player.getAvailableQualityLevels();
                  var quality = wanted.find(function (q) { return levels.includes(q); });
                  if (!quality) return;
                  player.setPlaybackQualityRange(quality, quality);
                  doneFor = video;
                } catch (e) {} // YouTube changed its player: leave the quality alone
              }, 1000);
            })();
            """;
    private static final String DESKTOP_PAGE = "file:///android_asset/desktop.html";
    private static final String ANDROID_AUTO = "com.google.android.projection.gearhead";
    private static final String STATE_URLS = "urls";
    private static final String STATE_TITLES = "titles";
    private static final String STATE_TAB = "tab";
    private static final String STATE_DESKTOP = "desktop";
    private static final int MAX_TABS = 8; // every tab uses memory
    private static final int CHOOSE_FILES = 1;

    /** One open page. After a restart, a tab loads its address when it is first shown. */
    private static class Tab {
        final WebView web;
        final Tab opener;
        String title;
        String waitingUrl;
        Boolean desktop; // the choice for this tab, or null to decide for each site

        Tab(WebView web, Tab opener) {
            this.web = web;
            this.opener = opener;
            if (opener != null) desktop = opener.desktop;
        }

        String url() {
            return waitingUrl != null ? waitingUrl : web.getUrl();
        }
    }

    private Store store;
    private SitePermissions permissions;
    private CarTyping typing;

    private FrameLayout root;
    private LinearLayout screen;
    private LinearLayout content;
    private View bar;
    private TextView tabCount;
    private ImageButton desktopButton;
    private FrameLayout page;
    private ProgressBar progress;
    private ListPanel panel;

    private final List<Tab> tabs = new ArrayList<>();
    private Tab tab;
    private WebView web; // the web view of the current tab

    private View fullscreenView;
    private WebChromeClient.CustomViewCallback fullscreenCallback;
    private ValueCallback<Uri[]> fileCallback;
    private AlertDialog dialog;
    private boolean clearHistoryWhenLoaded;
    private boolean pageCrashed;
    private int density;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        density = getResources().getConfiguration().densityDpi;
        store = new Store(this);
        permissions = new SitePermissions(this, store);
        typing = new CarTyping(this, this);

        root = new FrameLayout(this);
        root.setBackgroundColor(getColor(R.color.background));
        content = new LinearLayout(this);
        screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));
        screen.addView(typing.keyboard, new LinearLayout.LayoutParams(-1, -2));
        root.addView(screen, new FrameLayout.LayoutParams(-1, -1));

        page = new FrameLayout(this);
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(ColorStateList.valueOf(getColor(R.color.accent)));
        progress.setVisibility(View.GONE);
        // The bar's drawable is thinner than its view, so pull it up against the top edge.
        FrameLayout.LayoutParams top = new FrameLayout.LayoutParams(-1, dp(16), Gravity.TOP);
        top.topMargin = -dp(6);
        page.addView(progress, top);
        panel = new ListPanel(this);
        page.addView(panel, new FrameLayout.LayoutParams(-1, -1));
        arrange();
        setContentView(root);

        // Keep the page clear of system bars, screen cutouts and the keyboard.
        screen.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return WindowInsets.CONSUMED;
        });

        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);

        if (!restoreTabs(savedInstanceState)) openTab(HOME, null);
        if (!store.termsAccepted()) showTerms(true);
    }

    // ---- Tabs

    private Tab openTab(String url, Tab opener) {
        if (tabs.size() >= MAX_TABS) {
            toast(getString(R.string.too_many_tabs, MAX_TABS));
            return null;
        }
        Tab opened = new Tab(buildWebView(), opener);
        tabs.add(opened);
        select(opened);
        if (url != null) load(web, url);
        else if (opener != null) chooseVersion(web, opener.url());
        return opened;
    }

    private void select(Tab chosen) {
        panel.hide();
        if (chosen != tab) {
            closeFullscreen();
            if (web != null) {
                typing.hide();
                web.onPause(); // also stops its sound
                page.removeView(web);
            }
            tab = chosen;
            web = chosen.web;
            page.addView(web, 0, new FrameLayout.LayoutParams(-1, -1));
            web.onResume();
            web.requestFocus();
            showProgress(web.getProgress());
        }
        if (tab.waitingUrl != null) {
            String url = tab.waitingUrl;
            tab.waitingUrl = null;
            load(web, url);
        }
        tabCount.setText(String.valueOf(tabs.size()));
        showDesktopState();
    }

    private void closeTab(Tab closing) {
        int index = tabs.indexOf(closing);
        if (index < 0) return;
        tabs.remove(closing);
        if (tabs.isEmpty()) {
            openTab(HOME, null);
        } else if (closing == tab) {
            select(tabs.contains(closing.opener) ? closing.opener
                    : tabs.get(Math.min(index, tabs.size() - 1)));
        }
        closing.web.destroy();
        tabCount.setText(String.valueOf(tabs.size()));
    }

    private Tab tabOf(WebView view) {
        for (Tab t : tabs) if (t.web == view) return t;
        return null;
    }

    private boolean restoreTabs(Bundle state) {
        ArrayList<String> urls = state == null ? null : state.getStringArrayList(STATE_URLS);
        ArrayList<String> titles = state == null ? null : state.getStringArrayList(STATE_TITLES);
        if (urls == null || titles == null || urls.isEmpty()) return false;
        for (int i = 0; i < urls.size(); i++) {
            Tab restored = new Tab(buildWebView(), null);
            restored.waitingUrl = urls.get(i);
            restored.title = titles.get(i);
            String desktop = state.getString(STATE_DESKTOP + i);
            if (desktop != null) restored.desktop = Boolean.valueOf(desktop);
            tabs.add(restored);
        }
        select(tabs.get(Math.min(state.getInt(STATE_TAB), tabs.size() - 1)));
        return true;
    }

    /** Reopens the same pages after a restart. */
    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (pageCrashed) return; // go back to the tiles, not to the page that crashed
        ArrayList<String> urls = new ArrayList<>();
        ArrayList<String> titles = new ArrayList<>();
        for (Tab t : tabs) {
            urls.add(t.url() == null ? HOME : t.url());
            if (t.desktop != null) {
                state.putString(STATE_DESKTOP + titles.size(), t.desktop.toString());
            }
            titles.add(t.title);
        }
        state.putStringArrayList(STATE_URLS, urls);
        state.putStringArrayList(STATE_TITLES, titles);
        state.putInt(STATE_TAB, tabs.indexOf(tab));
    }

    /**
     * Moving between the phone and the car changes the screen density, but a WebView keeps its old
     * zoom. Start the activity again so everything is sized for the new screen.
     */
    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        typing.chooseKeyboard();
        if (config.densityDpi != density) {
            density = config.densityDpi;
            recreate();
        } else {
            arrange();
        }
    }

    // ---- Web pages

    @SuppressLint("SetJavaScriptEnabled")
    private WebView buildWebView() {
        WebView view = new CarWebView(this);
        view.setBackgroundColor(getColor(R.color.background));

        WebSettings s = view.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true); // also where home.html keeps the tiles
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setSupportMultipleWindows(true); // links that open a new tab

        view.setWebViewClient(new PageClient());
        view.setWebChromeClient(new PageChrome());
        view.setDownloadListener((url, agent, disposition, type, length) ->
                askDownload(view, url, agent, disposition, type, length));
        return view;
    }

    private void load(WebView view, String url) {
        chooseVersion(view, url);
        view.loadUrl(isDesktop(tabOf(view), url) ? desktopAddress(url) : url);
    }

    /** Asks for the computer or phone version of a site. Returns true if that changed. */
    private boolean chooseVersion(WebView view, String url) {
        String phone = WebSettings.getDefaultUserAgent(this);
        // The same words Chrome on Android uses for its "Desktop site" option.
        String computer = phone.replaceFirst("\\(Linux; Android[^)]*\\)", "(X11; Linux x86_64)")
                .replace("Version/4.0 ", "").replace(" Mobile ", " ");
        String wanted = isDesktop(tabOf(view), url) ? computer : phone;
        if (wanted.equals(view.getSettings().getUserAgentString())) return false;
        view.getSettings().setUserAgentString(wanted);
        return true;
    }

    /** The tab's own choice comes first, then the list of desktop sites. */
    private boolean isDesktop(Tab t, String url) {
        String host = url == null ? null : Uri.parse(url).getHost();
        // Google's sign-in page must always see what this app really is.
        if ("accounts.google.com".equals(host)) return false;
        if (t != null && t.desktop != null) return t.desktop;
        return host != null && store.desktopSiteFor(siteOf(url)) != null;
    }

    /** m.example.com and en.m.example.org are phone addresses, whatever version is asked for. */
    private static String desktopAddress(String url) {
        return url.replaceFirst("^(https?://)m\\.", "$1www.")
                .replaceFirst("^(https?://[^/.]+)\\.m\\.", "$1.");
    }

    /** The switch in the menu: changes the site everywhere, and drops this tab's own choice. */
    private void setDesktopSite(String url, boolean on) {
        if (on) {
            store.setDesktopSite(siteOf(url), true);
        } else {
            String site;
            while ((site = store.desktopSiteFor(siteOf(url))) != null) {
                store.setDesktopSite(site, false);
            }
        }
        tab.desktop = null;
        panel.hide();
        load(web, url);
    }

    /** Requests from desktop.html, such as carweb://desktop/add?site=example.com */
    private void onDesktopPage(WebView view, Uri request) {
        String site = request.getQueryParameter("site");
        if (!"desktop".equals(request.getHost()) || site == null) return;
        if ("/add".equals(request.getPath())) store.setDesktopSite(siteOf("https://" + site), true);
        if ("/remove".equals(request.getPath())) store.setDesktopSite(site, false);
        fillDesktopPage(view);
    }

    private void fillDesktopPage(WebView view) {
        Set<String> recent = new LinkedHashSet<>();
        for (Store.Page p : store.pages(Store.HISTORY)) {
            String host = Uri.parse(p.url()).getHost();
            if (host != null && !"accounts.google.com".equals(host)
                    && store.desktopSiteFor(siteOf(p.url())) == null && recent.size() < 8) {
                recent.add(siteOf(p.url()));
            }
        }
        view.evaluateJavascript("show(" + new JSONArray(store.desktopSites()) + ","
                + new JSONArray(recent) + ")", null);
    }

    /** The name a site has in the list, the same for its phone and computer addresses. */
    private static String siteOf(String url) {
        return hostOf(desktopAddress(url));
    }

    private void toggleDesktop() {
        String url = web.getUrl();
        tab.desktop = !isDesktop(tab, url);
        toast(getString(tab.desktop ? R.string.desktop_on : R.string.desktop_off));
        showDesktopState();
        panel.hide();
        if (URLUtil.isNetworkUrl(url)) load(web, url);
    }

    private void showDesktopState() {
        boolean on = isDesktop(tab, web.getUrl());
        desktopButton.setImageTintList(ColorStateList.valueOf(
                getColor(on ? R.color.accent : R.color.text)));
        desktopButton.setStateDescription(getString(on ? R.string.on : R.string.off));
    }

    private class PageClient extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
            // Sites try to open their own apps with intent:// style links. Stay in the page.
            String url = request.getUrl().toString();
            if (!URLUtil.isNetworkUrl(url)) {
                // Only the app's own page may change settings, never a website.
                if (DESKTOP_PAGE.equals(v.getUrl()) && "carweb".equals(request.getUrl().getScheme())) {
                    onDesktopPage(v, request.getUrl());
                }
                return true;
            }
            if (!request.isForMainFrame()) return false;
            // A site that redirects to its phone address must not be sent back again and again.
            String address = isDesktop(tabOf(v), url) && !request.isRedirect()
                    ? desktopAddress(url) : url;
            if (!chooseVersion(v, url) && address.equals(url)) return false;
            v.loadUrl(address); // start again as the right version
            return true;
        }

        @Override
        public void doUpdateVisitedHistory(WebView v, String url, boolean isReload) {
            if (v == web) showDesktopState();
            if (!isReload && URLUtil.isNetworkUrl(url)) store.add(Store.HISTORY, url, v.getTitle());
        }

        @Override
        public void onPageFinished(WebView v, String url) {
            if (DESKTOP_PAGE.equals(url)) fillDesktopPage(v);
            if (isYouTube(url)) v.evaluateJavascript(YOUTUBE_QUALITY_JS, null);
            if (clearHistoryWhenLoaded && v == web && isHome(url)) {
                clearHistoryWhenLoaded = false;
                v.clearHistory();
            }
        }

        @Override
        public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail detail) {
            // A heavy page ran out of memory: start again instead of crashing. Tabs share one
            // process, so this is called for each of them.
            if (!pageCrashed) {
                pageCrashed = true;
                recreate();
            }
            return true;
        }
    }

    private class PageChrome extends WebChromeClient {
        @Override
        public void onProgressChanged(WebView v, int percent) {
            if (v == web) showProgress(percent);
        }

        @Override
        public void onReceivedTitle(WebView v, String title) {
            Tab t = tabOf(v);
            if (t != null) t.title = title;
            if (v.getUrl() != null) store.setLatestTitle(v.getUrl(), title);
        }

        @Override
        public boolean onCreateWindow(WebView v, boolean isDialog, boolean byUser, Message result) {
            if (!byUser || v != web) return false; // pop-ups that nobody asked for
            Tab opened = openTab(null, tab);
            if (opened == null) return false;
            ((WebView.WebViewTransport) result.obj).setWebView(opened.web);
            result.sendToTarget();
            return true;
        }

        @Override
        public void onCloseWindow(WebView v) {
            Tab t = tabOf(v);
            if (t != null && t.opener != null) root.post(() -> closeTab(t));
        }

        @Override
        public void onGeolocationPermissionsShowPrompt(String origin,
                GeolocationPermissions.Callback callback) {
            // The app remembers the answer itself, so the web view does not need to.
            permissions.askLocation(Uri.parse(origin), yes -> callback.invoke(origin, yes, false));
        }

        @Override
        public void onPermissionRequest(PermissionRequest request) {
            permissions.ask(request);
        }

        @Override
        public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> callback,
                FileChooserParams params) {
            if (fileCallback != null) fileCallback.onReceiveValue(null);
            fileCallback = callback;
            Intent intent = params.createIntent();
            if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            }
            try {
                startActivityForResult(intent, CHOOSE_FILES);
            } catch (ActivityNotFoundException e) {
                fileCallback = null;
                toast(getString(R.string.no_file_app));
                return false;
            }
            return true;
        }

        @Override
        public void onShowCustomView(View v, CustomViewCallback callback) {
            if (fullscreenView != null) {
                callback.onCustomViewHidden();
                return;
            }
            fullscreenView = v;
            fullscreenCallback = callback;
            v.setBackgroundColor(Color.BLACK);
            root.addView(v, new FrameLayout.LayoutParams(-1, -1));
            typing.hide();
            screen.setVisibility(View.INVISIBLE);
            updateSystemBars();
        }

        @Override
        public void onHideCustomView() {
            closeFullscreen();
        }
    }

    private void showProgress(int percent) {
        progress.setProgress(percent);
        progress.setVisibility(percent > 0 && percent < 100 ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        if (code != CHOOSE_FILES || fileCallback == null) return;
        List<Uri> files = new ArrayList<>();
        if (result == RESULT_OK && data != null) {
            ClipData several = data.getClipData();
            if (several != null) {
                for (int i = 0; i < several.getItemCount(); i++) files.add(several.getItemAt(i).getUri());
            } else {
                files.add(data.getData());
            }
        }
        // Only files handed over by a file app, never a path into this app's own data.
        files.removeIf(f -> f == null || !"content".equals(f.getScheme())
                || String.valueOf(f.getAuthority()).startsWith(getPackageName()));
        fileCallback.onReceiveValue(files.isEmpty() ? null : files.toArray(new Uri[0]));
        fileCallback = null;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        permissions.onResult(code, names);
    }

    private void askDownload(WebView from, String url, String agent, String disposition,
            String type, long length) {
        if (!URLUtil.isNetworkUrl(url)) {
            toast(getString(R.string.download_unsupported));
            return;
        }
        String name = URLUtil.guessFileName(url, disposition, type);
        if (length > Environment.getExternalStorageDirectory().getUsableSpace()) {
            toast(getString(R.string.download_no_space));
            return;
        }
        String size = length > 0 ? Formatter.formatShortFileSize(this, length)
                : getString(R.string.unknown_size);
        String site = Uri.parse(url).getHost();
        show(new AlertDialog.Builder(this)
                .setMessage(getString(R.string.ask_download, name, size, site))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.download, (d, w) -> {
                    DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url))
                            .setTitle(name)
                            .setMimeType(type)
                            .addRequestHeader("User-Agent", agent)
                            .setNotificationVisibility(DownloadManager.Request
                                    .VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
                    String cookies = CookieManager.getInstance().getCookie(url);
                    if (cookies != null) request.addRequestHeader("Cookie", cookies);
                    getSystemService(DownloadManager.class).enqueue(request);
                    toast(getString(R.string.download_started));
                }));
        // A tab that was opened only for this download has nothing to show.
        Tab t = tabOf(from);
        if (t != null && t.opener != null && from.getUrl() == null) root.post(() -> closeTab(t));
    }

    /** Keeps the page's text field active while the phone's typing screen has the focus. */
    private static class CarWebView extends WebView {
        CarWebView(Context context) {
            super(context);
        }

        @Override
        public void onWindowFocusChanged(boolean hasFocus) {
            super.onWindowFocusChanged(hasFocus || PhoneInputActivity.isOpen());
        }

        @Override
        public boolean hasWindowFocus() {
            return super.hasWindowFocus() || PhoneInputActivity.isOpen();
        }
    }

    // ---- Typing in the car

    @Override
    public WebView web() {
        return web;
    }

    @Override
    public boolean canType() {
        return fullscreenView == null && !panel.isShowing();
    }

    @Override
    public void onTypingChanged(boolean isTyping) {
        bar.setVisibility(isTyping ? View.GONE : View.VISIBLE); // the page needs the room
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        boolean handled = super.dispatchTouchEvent(event);
        typing.onTouch(event);
        return handled;
    }

    // ---- Buttons: beside the page on a wide screen (the car), below it on a tall one (the phone)

    private void arrange() {
        Configuration config = getResources().getConfiguration();
        boolean wide = config.screenWidthDp >= config.screenHeightDp;
        content.removeAllViews();
        content.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(wide ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER);
        addButton(buttons, wide, imageButton(R.drawable.ic_home), R.string.home, this::goHome);
        addButton(buttons, wide, imageButton(R.drawable.ic_back), R.string.back, this::goBack);
        addButton(buttons, wide, imageButton(R.drawable.ic_reload), R.string.reload, () -> web.reload());
        desktopButton = imageButton(R.drawable.ic_desktop);
        addButton(buttons, wide, desktopButton, R.string.desktop_site, this::toggleDesktop);
        if (web != null) showDesktopState();
        addButton(buttons, wide, tabsButton(), R.string.tabs, this::showTabs);
        addButton(buttons, wide, imageButton(R.drawable.ic_menu), R.string.menu, this::showMenu);

        LinearLayout.LayoutParams pageParams = wide
                ? new LinearLayout.LayoutParams(0, -1, 1f) : new LinearLayout.LayoutParams(-1, 0, 1f);
        if (wide) {
            ScrollView scroll = new ScrollView(this); // for very low screens
            scroll.setFillViewport(true);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(buttons, new FrameLayout.LayoutParams(-1, -2));
            bar = scroll;
            content.addView(bar, new LinearLayout.LayoutParams(dp(72), -1));
            content.addView(page, pageParams);
        } else {
            bar = buttons;
            content.addView(page, pageParams);
            content.addView(bar, new LinearLayout.LayoutParams(-1, dp(68)));
        }
        bar.setBackgroundColor(getColor(R.color.rail));
        if (typing.isShowing()) bar.setVisibility(View.GONE);
    }

    private void addButton(LinearLayout buttons, boolean wide, View button, int label,
            Runnable action) {
        button.setContentDescription(getString(label));
        button.setOnClickListener(v -> {
            typing.hide();
            action.run();
        });
        buttons.addView(button, wide ? new LinearLayout.LayoutParams(-1, dp(64))
                : new LinearLayout.LayoutParams(0, -1, 1f));
    }

    private ImageButton imageButton(int icon) {
        ImageButton button = new ImageButton(this, null, android.R.attr.borderlessButtonStyle);
        button.setImageResource(icon);
        return button;
    }

    /** A square with the number of open tabs. */
    private View tabsButton() {
        tabCount = new TextView(this);
        tabCount.setText(String.valueOf(tabs.size()));
        tabCount.setTextSize(18);
        tabCount.setTextColor(getColor(R.color.text));
        tabCount.setGravity(Gravity.CENTER);
        GradientDrawable outline = new GradientDrawable();
        outline.setCornerRadius(dp(7));
        outline.setStroke(dp(3), getColor(R.color.text));
        tabCount.setBackground(outline);
        FrameLayout button = new FrameLayout(this);
        button.addView(tabCount, new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER));
        return button;
    }

    private void goHome() {
        closeFullscreen();
        panel.hide();
        if (isHome(web.getUrl())) {
            web.evaluateJavascript("handleBack()", null); // close its window or editing mode
            return;
        }
        clearHistoryWhenLoaded = true;
        web.loadUrl(HOME);
    }

    /** Closes one thing at a time, and the app only when nothing else is left. */
    private void goBack() {
        if (typing.isShowing()) {
            typing.stop();
        } else if (fullscreenView != null) {
            closeFullscreen();
        } else if (panel.isShowing()) {
            panel.hide();
        } else if (isHome(web.getUrl()) && tab.opener == null) {
            // The tile page first closes its own window or editing mode.
            web.evaluateJavascript("handleBack()", handled -> {
                if (!"true".equals(handled)) finish();
            });
        } else if (web.canGoBack()) {
            WebBackForwardList visited = web.copyBackForwardList();
            chooseVersion(web, visited.getItemAtIndex(visited.getCurrentIndex() - 1).getUrl());
            web.goBack();
        } else if (tabs.contains(tab.opener)) {
            closeTab(tab); // back to the page that opened this tab
        } else {
            goHome();
        }
    }

    // ---- Menu and lists

    private void showMenu() {
        String url = web.getUrl();
        List<ListPanel.Row> rows = new ArrayList<>();
        if (URLUtil.isNetworkUrl(url)) {
            boolean marked = store.contains(Store.BOOKMARKS, url);
            rows.add(row(marked ? R.string.remove_bookmark : R.string.add_bookmark, () -> {
                if (marked) store.remove(Store.BOOKMARKS, url);
                else store.add(Store.BOOKMARKS, url, web.getTitle());
                toast(getString(marked ? R.string.bookmark_removed : R.string.bookmark_added));
                panel.hide();
            }));
        }
        if (URLUtil.isNetworkUrl(url) && !"accounts.google.com".equals(Uri.parse(url).getHost())) {
            boolean listed = store.desktopSiteFor(siteOf(url)) != null;
            rows.add(new ListPanel.Row(getString(R.string.desktop_always, siteOf(url)),
                    getString(listed ? R.string.on : R.string.off), listed,
                    () -> setDesktopSite(url, !listed), null));
        }
        rows.add(row(R.string.new_tab, () -> openTab(HOME, null)));
        rows.add(row(R.string.bookmarks, () -> showPages(Store.BOOKMARKS)));
        rows.add(row(R.string.history, () -> showPages(Store.HISTORY)));
        rows.add(row(R.string.downloads, () -> {
            try {
                startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
            } catch (ActivityNotFoundException e) {
                toast(getString(R.string.no_file_app));
            }
        }));
        rows.add(row(R.string.desktop_sites, () -> {
            panel.hide();
            web.loadUrl(DESKTOP_PAGE);
        }));
        rows.add(row(R.string.reset_permissions, () -> confirm(R.string.reset_permissions_ask, () -> {
            store.clearPermissions();
            toast(getString(R.string.done));
        })));
        rows.add(row(R.string.clear_data, () -> confirm(R.string.clear_data_ask, () -> {
            store.clear(Store.HISTORY);
            CookieManager.getInstance().removeAllCookies(null);
            web.clearCache(true);
            toast(getString(R.string.done));
        })));
        rows.add(row(R.string.terms_title, () -> showTerms(false)));
        rows.add(0, typing.isOnCarScreen() ? row(R.string.exit, this::finish)
                : row(R.string.open_android_auto, this::openAndroidAuto));
        panel.show(R.string.menu, rows, 0, 0, null);
    }

    private ListPanel.Row row(int title, Runnable open) {
        return new ListPanel.Row(getString(title), null, false, open, null);
    }

    private void showTabs() {
        List<ListPanel.Row> rows = new ArrayList<>();
        for (Tab t : tabs) {
            boolean home = isHome(t.url());
            String title = home ? getString(R.string.app_name)
                    : t.title == null || t.title.isEmpty() ? t.url() : t.title;
            rows.add(new ListPanel.Row(title, home ? getString(R.string.tiles) : hostOf(t.url()),
                    t == tab, () -> select(t), () -> {
                        closeTab(t);
                        showTabs();
                    }));
        }
        panel.show(R.string.tabs, rows, 0, R.string.new_tab, () -> openTab(HOME, null));
    }

    private void showPages(String list) {
        boolean history = list.equals(Store.HISTORY);
        List<ListPanel.Row> rows = new ArrayList<>();
        Store.Page last = null;
        for (Store.Page p : store.pages(list)) {
            // Some sites change their address all the time, such as a map. List them once.
            if (history && last != null && last.title().equals(p.title())
                    && hostOf(last.url()).equals(hostOf(p.url()))) continue;
            last = p;
            rows.add(new ListPanel.Row(p.title(), hostOf(p.url()), false, () -> {
                panel.hide();
                load(web, p.url());
            }, () -> {
                store.remove(list, p.url());
                showPages(list);
            }));
        }
        panel.show(history ? R.string.history : R.string.bookmarks, rows,
                history ? R.string.no_history : R.string.no_bookmarks, 0, null);
    }

    private void confirm(int question, Runnable action) {
        show(new AlertDialog.Builder(this)
                .setMessage(question)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.clear, (d, w) -> action.run()));
    }

    /** The first time, the terms must be accepted before the app can be used. */
    /** Phones hide Android Auto inside their settings. Without it, shows its Google Play page. */
    private void openAndroidAuto() {
        panel.hide();
        Intent settings = new Intent(Intent.ACTION_APPLICATION_PREFERENCES).setPackage(ANDROID_AUTO);
        Intent store = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + ANDROID_AUTO));
        for (Intent intent : List.of(settings, store)) {
            try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                // Try the next one.
            }
        }
        toast(getString(R.string.no_android_auto));
    }

    private void showTerms(boolean mustAccept) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(R.string.terms_title)
                .setMessage(R.string.terms);
        if (mustAccept) {
            builder.setCancelable(false)
                    .setPositiveButton(R.string.terms_accept, (d, w) -> store.acceptTerms())
                    .setNegativeButton(R.string.terms_decline, (d, w) -> finish());
        } else {
            builder.setPositiveButton(R.string.close, null);
        }
        show(builder);
    }

    private void show(AlertDialog.Builder builder) {
        dialog = builder.show();
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    // ---- Full-screen video

    private void closeFullscreen() {
        if (fullscreenView == null) return;
        root.removeView(fullscreenView);
        fullscreenView = null;
        screen.setVisibility(View.VISIBLE);
        updateSystemBars();
        WebChromeClient.CustomViewCallback callback = fullscreenCallback;
        fullscreenCallback = null;
        callback.onCustomViewHidden();
    }

    /**
     * Hides the phone's bars during a full-screen video, and Android Auto's large Back and Home
     * bar all the time: this app has its own buttons. A swipe from the edge brings them back.
     */
    private void updateSystemBars() {
        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller == null) return;
        if (fullscreenView == null && !typing.isOnCarScreen()) {
            controller.show(WindowInsets.Type.systemBars());
        } else {
            controller.setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            controller.hide(WindowInsets.Type.systemBars());
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) updateSystemBars(); // dialogs and other apps can bring the bars back
    }

    // ---- Helpers and lifecycle

    private static boolean isHome(String url) {
        return url == null || url.startsWith(HOME);
    }

    private static String hostOf(String url) {
        String host = url == null ? null : Uri.parse(url).getHost();
        return host == null ? "" : host.replaceFirst("^(www|m)\\.", "");
    }

    private static boolean isYouTube(String url) {
        String host = url == null ? null : Uri.parse(url).getHost();
        return host != null && (host.equals("youtube.com") || host.endsWith(".youtube.com"));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onStart() {
        super.onStart();
        web.onResume();
        typing.chooseKeyboard();
        updateSystemBars();
    }

    @Override
    protected void onStop() {
        // Android Auto closes the app when the car moves, so pause the page here.
        typing.hide();
        web.onPause();
        CookieManager.getInstance().flush(); // stay signed in to sites next time
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        typing.close();
        permissions.close();
        if (dialog != null) dialog.dismiss();
        if (fileCallback != null) fileCallback.onReceiveValue(null);
        for (Tab t : tabs) {
            if (t.web.getParent() instanceof ViewGroup parent) parent.removeView(t.web);
            t.web.destroy();
        }
        super.onDestroy();
    }
}
