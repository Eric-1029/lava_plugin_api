package com.lavacrafter.plugin.api;

import android.os.ParcelFileDescriptor;
import com.lavacrafter.plugin.api.IHostBridge;
import com.lavacrafter.plugin.api.IPluginEvents;

interface ILavaPlugin {
    int negotiate(int major, int minor);
    oneway void openSession(String sessionId, in ParcelFileDescriptor source, long revision,
            IHostBridge host, IPluginEvents events);
    oneway void evaluate(String sessionId, long generation, long sourceRevision, in ParcelFileDescriptor draft,
                         double minX, double maxX, double minY, double maxY, int sampleCount);
    oneway void requestSave(String sessionId, long requestId, in ParcelFileDescriptor draft);
    oneway void closeSession(String sessionId);
}
