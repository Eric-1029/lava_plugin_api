package com.lavacrafter.plugin.math;
import android.os.ParcelFileDescriptor;
import com.lavacrafter.plugin.api.document.IDocumentHost;
import com.lavacrafter.plugin.math.IMathEvents;

interface IMathPlugin {
    oneway void openSession(String sessionId, String documentId, in ParcelFileDescriptor source, long revision,
        IDocumentHost host, IMathEvents events);
    oneway void evaluate(String sessionId, long generation, long sourceRevision, in ParcelFileDescriptor draft,
        double minX, double maxX, double minY, double maxY, int sampleCount);
    oneway void requestSave(String sessionId, String transactionId, in ParcelFileDescriptor draft);
    oneway void closeSession(String sessionId);
}
