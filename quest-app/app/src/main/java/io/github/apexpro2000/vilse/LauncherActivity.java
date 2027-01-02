package io.github.apexpro2000.vilse;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import androidx.browser.customtabs.CustomTabsCallback;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/** Starts the little server with the game in it, then opens it in the headset's browser, straight in VR. */
public class LauncherActivity extends com.meta.androidbrowserhelper.trusted.LauncherActivity {
    private static final String GAME = "index.html";

    @Override
    protected void onCreate(Bundle saved) {
        final Context app = getApplicationContext();
        boolean ok = false;
        try {
            ok = GameServer.begin(new GameServer.Game() {
                @Override public InputStream open() throws IOException { return app.getAssets().open(GAME); }
                @Override public long length() throws IOException {
                    try (AssetFileDescriptor f = app.getAssets().openFd(GAME)) { return f.getLength(); }
                }
            }, GameServer.links(getPackageName(), fingerprint()));
        } catch (Exception e) {
            android.util.Log.e("VILSE", "the game could not be handed over", e);
        }
        if (!ok) Toast.makeText(app, "VILSE VR could not start. Restart the headset and try again.", Toast.LENGTH_LONG).show();
        super.onCreate(saved);
    }

    // it has to say localhost: the headset's browser does not accept 127.0.0.1 here.
    // mic tells the game what the answer to the microphone question was
    @Override
    protected Uri getLaunchingUrl() {
        Uri u = Uri.parse("http://localhost:" + GameServer.PORT + "/?app=1&mic=" + (micAllowed() ? 1 : 0));
        android.util.Log.i("VILSE", "opening " + u);
        return u;
    }

    // ----- the microphone, for voice chat -----
    // Nobody else asks for it: the browser uses what this app is allowed to do. So ask before VR starts, where the
    // question can be seen, and go on with either answer. Once it is allowed, the headset does not ask again

    private boolean micAllowed() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    // ----- hand tracking -----
    // Most headsets allow it when the app is installed. If one wants to ask, it asks here as well, but only once

    private static final String HANDS = "com.oculus.permission.HAND_TRACKING";

    private boolean askForHands() {
        if (checkSelfPermission(HANDS) == PackageManager.PERMISSION_GRANTED) return false;
        SharedPreferences asked = getSharedPreferences("asked", Context.MODE_PRIVATE);
        if (asked.getBoolean("hands", false)) return false;
        asked.edit().putBoolean("hands", true).apply();
        return true;
    }

    @Override
    protected boolean shouldLaunchImmediately() {
        List<String> ask = new ArrayList<>();
        if (!micAllowed()) ask.add(Manifest.permission.RECORD_AUDIO);
        if (askForHands()) ask.add(HANDS);
        if (ask.isEmpty()) return true;
        requestPermissions(ask.toArray(new String[0]), 1);
        // the question covers this screen. If nothing did that for a while, it is not coming: start without it
        new Handler(Looper.getMainLooper()).postDelayed(() -> { if (!covered) go(); }, 5000);
        return false;
    }

    private boolean covered, gone;

    private void go() {
        if (gone) return;
        gone = true;
        launchTwa();
    }

    @Override
    protected void onPause() {
        super.onPause();
        covered = true;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        go();
    }

    /** who signed this app, straight from the system, so the proof in assetlinks.json always fits */
    private byte[] fingerprint() throws Exception {
        PackageInfo p = getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
        return MessageDigest.getInstance("SHA-256").digest(p.signingInfo.getApkContentsSigners()[0].toByteArray());
    }

    // the standard one closes the app over small things, such as a page that is not found
    protected CustomTabsCallback getCustomTabsCallback() {
        return new CustomTabsCallback();
    }
}
