package io.github.apexpro2000.vilse;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;
import androidx.browser.customtabs.CustomTabsCallback;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;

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

    // it has to say localhost: the headset's browser does not accept 127.0.0.1 here
    @Override
    protected Uri getLaunchingUrl() {
        return Uri.parse("http://localhost:" + GameServer.PORT + "/?app=1");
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
