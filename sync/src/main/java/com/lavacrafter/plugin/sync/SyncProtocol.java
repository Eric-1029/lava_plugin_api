// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.sync;

/**
 * The sync capability: a transport app (Lava Connect) opens byte channels to trusted devices for a sync
 * client app (Lava Note). Both apps serve an {@code ILavaPlugin} under their own action, and
 * {@code getCapability(CAPABILITY, MAJOR, minor)} returns the role that service plays: an
 * {@link ISyncTransport} from the transport, an {@link ISyncReceiver} from the client.
 */
public final class SyncProtocol {
    public static final String CAPABILITY = "com.lavacrafter.sync";
    public static final int MAJOR = 1;
    public static final int MINOR = 0;
    /** Action of the transport app's service; the client binds it with the transport's package set. */
    public static final String ACTION_TRANSPORT = "com.lavacrafter.sync.TRANSPORT";
    /** Action of the client app's service; the transport binds it with the client's package set. */
    public static final String ACTION_RECEIVER = "com.lavacrafter.sync.RECEIVER";
    /**
     * Appended to the client's application ID to name the signature permission that guards both services.
     * Both apps declare and request it, so it is granted whichever app is installed first.
     */
    public static final String PERMISSION_SUFFIX = ".permission.SYNC";
    public static final int MAX_DEVICE_ID_CHARS = 128;

    /**
     * 1 to 128 lowercase ASCII letters, digits, '-', '_' or '.', starting with a letter or digit and not ending
     * with '.'. A valid ID is therefore also a single file name: never "." or "..", no separator, and two
     * different IDs stay different on storage that ignores case or drops a trailing dot.
     */
    public static boolean isValidDeviceId(String deviceId) {
        if (deviceId == null || deviceId.isEmpty() || deviceId.length() > MAX_DEVICE_ID_CHARS) return false;
        if (!isLowercaseLetterOrDigit(deviceId.charAt(0))) return false;
        if (deviceId.charAt(deviceId.length() - 1) == '.') return false;
        for (int i = 1; i < deviceId.length(); i++) {
            char c = deviceId.charAt(i);
            if (!isLowercaseLetterOrDigit(c) && c != '-' && c != '_' && c != '.') return false;
        }
        return true;
    }

    private static boolean isLowercaseLetterOrDigit(char c) {
        return (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
    }

    /** The signature permission for a client with this application ID, e.g. {@code com.example.notes.permission.SYNC}. */
    public static String permission(String clientApplicationId) {
        return clientApplicationId + PERMISSION_SUFFIX;
    }

    private SyncProtocol() {}
}
