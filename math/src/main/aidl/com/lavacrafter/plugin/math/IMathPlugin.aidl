package com.lavacrafter.plugin.math;
import android.os.ParcelFileDescriptor;
import com.lavacrafter.plugin.math.IMathEvents;

interface IMathPlugin {
    oneway void openSession(String sessionId, IMathEvents events);
    oneway void evaluate(String sessionId, long generation, long sourceRevision, String expression,
        double minX, double maxX, double minY, double maxY, int sampleCount, in ParcelFileDescriptor output);
    oneway void cancel(String sessionId, long generation);
    oneway void closeSession(String sessionId);
    oneway void evaluateExact(String sessionId, long generation, long sourceRevision, String expression,
        int budgetMillis, in ParcelFileDescriptor output);
    oneway void cancelExact(String sessionId, long generation);
    oneway void evaluateInputs(String sessionId, long generation, long sourceRevision, in String[] inputs,
        int budgetMillis, in ParcelFileDescriptor output);
    oneway void evaluateGraph(String sessionId, long generation, long sourceRevision, String input, String defaultVariable,
        double minAxis, double maxAxis, double minValue, double maxValue, double domainMin, double domainMax,
        int sampleCount, int budgetMillis, in ParcelFileDescriptor output);
    oneway void solveGraphs(String sessionId, long generation, long sourceRevision, in byte[] request,
        int budgetMillis, in ParcelFileDescriptor output);
    oneway void evaluateGeometry(String sessionId, long generation, long sourceRevision, in byte[] request,
        int budgetMillis, in ParcelFileDescriptor output);
    /** math2/6, exact lane: writes one GraphAnalysis1 for the raw function input. */
    oneway void analyzeGraph(String sessionId, long generation, long sourceRevision, String input, String defaultVariable,
        int budgetMillis, in ParcelFileDescriptor output);
}
