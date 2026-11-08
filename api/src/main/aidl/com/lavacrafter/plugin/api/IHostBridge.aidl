package com.lavacrafter.plugin.api;

import android.os.ParcelFileDescriptor;

interface IHostBridge {
    ParcelFileDescriptor beginWrite(String sessionId, long baseRevision, long requestId);
    long finishWrite(String sessionId, long baseRevision, long requestId, int length, String sha256);
}
