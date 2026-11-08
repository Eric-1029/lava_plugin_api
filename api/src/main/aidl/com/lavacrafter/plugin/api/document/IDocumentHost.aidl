package com.lavacrafter.plugin.api.document;
import android.os.ParcelFileDescriptor;

interface IDocumentHost {
    ParcelFileDescriptor beginWrite(String sessionId, long baseRevision, String transactionId);
    long finishWrite(String sessionId, long baseRevision, String transactionId, int length, String sha256);
}
