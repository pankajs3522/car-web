// Originally written by Pankaj Sharma - https://theencryptedone.com
package app.carweb.launcher;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.webkit.PermissionRequest;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Asks before a site may use the location, camera, microphone or protected video. */
class SitePermissions {

    private static final int FIRST_CODE = 100;

    private final Activity activity;
    private final Store store;
    private final Map<Integer, Consumer<Boolean>> waiting = new HashMap<>();
    private int nextCode = FIRST_CODE;
    private AlertDialog dialog;

    SitePermissions(Activity activity, Store store) {
        this.activity = activity;
        this.store = store;
    }

    void askLocation(Uri site, Consumer<Boolean> answer) {
        ask(site, "location", R.string.ask_location, answer,
                Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION);
    }

    void ask(PermissionRequest request) {
        askNext(request, 0, new ArrayList<>());
    }

    /** One question for each thing the site wants, then a single answer to the site. */
    private void askNext(PermissionRequest request, int index, List<String> allowed) {
        String[] resources = request.getResources();
        if (index == resources.length) {
            if (allowed.isEmpty()) request.deny();
            else request.grant(allowed.toArray(new String[0]));
            return;
        }
        String resource = resources[index];
        Consumer<Boolean> next = yes -> {
            if (yes) allowed.add(resource);
            askNext(request, index + 1, allowed);
        };
        Uri site = request.getOrigin();
        switch (resource) {
            case PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                    ask(site, "camera", R.string.ask_camera, next, Manifest.permission.CAMERA);
            case PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                    ask(site, "microphone", R.string.ask_microphone, next,
                            Manifest.permission.RECORD_AUDIO);
            case PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID ->
                    ask(site, "protected", R.string.ask_protected, next);
            default -> next.accept(false);
        }
    }

    private void ask(Uri site, String kind, int question, Consumer<Boolean> answer,
            String... needed) {
        Boolean saved = store.permission(site, kind);
        if (saved != null) {
            if (saved) askAndroid(needed, answer);
            else answer.accept(false);
            return;
        }
        dialog = new AlertDialog.Builder(activity)
                .setMessage(activity.getString(question, site.getHost()))
                .setPositiveButton(R.string.allow, (d, w) -> {
                    store.setPermission(site, kind, true);
                    askAndroid(needed, answer);
                })
                .setNegativeButton(R.string.block, (d, w) -> {
                    store.setPermission(site, kind, false);
                    answer.accept(false);
                })
                .setOnCancelListener(d -> answer.accept(false)) // ask again next time
                .show();
    }

    /** Android's own permission, which the app needs before any site can have it. */
    private void askAndroid(String[] needed, Consumer<Boolean> answer) {
        if (needed.length == 0 || isGranted(needed[0])) {
            answer.accept(true);
            return;
        }
        int code = nextCode++;
        waiting.put(code, answer);
        activity.requestPermissions(needed, code);
    }

    /** The first permission is the one that matters: approximate location is enough. */
    private boolean isGranted(String permission) {
        return activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    void onResult(int code, String[] needed) {
        Consumer<Boolean> answer = waiting.remove(code);
        if (answer == null) return;
        boolean granted = needed.length > 0 && isGranted(needed[0]);
        if (!granted) Toast.makeText(activity, R.string.allow_on_phone, Toast.LENGTH_LONG).show();
        answer.accept(granted);
    }

    void close() {
        if (dialog != null) dialog.dismiss();
    }
}
