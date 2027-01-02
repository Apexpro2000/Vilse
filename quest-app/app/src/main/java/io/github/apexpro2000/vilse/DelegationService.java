package io.github.apexpro2000.vilse;

import com.meta.androidbrowserhelper.horizonpermissions.PermissionRequestExtraCommandHandler;

/** Lets the browser ask for the microphone in the name of this app. */
public class DelegationService extends com.meta.androidbrowserhelper.trusted.DelegationService {
    @Override
    public void onCreate() {
        super.onCreate();
        registerExtraCommandHandler(new PermissionRequestExtraCommandHandler());
    }
}
