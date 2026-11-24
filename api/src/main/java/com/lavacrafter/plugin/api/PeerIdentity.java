// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.api;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Binder;

public final class PeerIdentity {
    public static int requireTrustedPackage(Context context, String expectedPackage) {
        try {
            int uid = context.getPackageManager().getApplicationInfo(expectedPackage, 0).uid;
            if (context.getPackageManager().checkSignatures(context.getPackageName(), expectedPackage)
                    != PackageManager.SIGNATURE_MATCH) {
                throw new SecurityException("Untrusted package signature: " + expectedPackage);
            }
            return uid;
        } catch (PackageManager.NameNotFoundException error) {
            throw new SecurityException("Package not installed: " + expectedPackage, error);
        }
    }

    public static int requireCaller(Context context, String expectedPackage) {
        int expectedUid = requireTrustedPackage(context, expectedPackage);
        if (Binder.getCallingUid() != expectedUid) {
            throw new SecurityException("Unexpected Binder caller UID");
        }
        return expectedUid;
    }

    private PeerIdentity() {}
}
