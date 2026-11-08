package com.lavacrafter.plugin.math;
import android.os.ParcelFileDescriptor;
import com.lavacrafter.plugin.math.IMathEvents;

interface IMathPlugin {
    oneway void openSession(String sessionId, IMathEvents events);
    oneway void evaluate(String sessionId, long generation, long sourceRevision, String expression,
        double minX, double maxX, double minY, double maxY, int sampleCount, in ParcelFileDescriptor output);
    oneway void cancel(String sessionId, long generation);
    oneway void closeSession(String sessionId);
}
