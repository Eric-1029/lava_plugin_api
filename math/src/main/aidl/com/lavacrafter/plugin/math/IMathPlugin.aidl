// SPDX-License-Identifier: Apache-2.0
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
    /**
     * math2/7, plot lane: recognizes a parametric, polar or implicit curve in the raw input and writes one
     * CurveResult1, reported through onEvaluated.
     */
    oneway void evaluateCurve(String sessionId, long generation, long sourceRevision, String input,
        double parameterMin, double parameterMax, double minX, double maxX, double minY, double maxY,
        double unitsPerPixelX, double unitsPerPixelY, int maxPoints, int budgetMillis, in ParcelFileDescriptor output);
    /**
     * math2/8, exact lane: writes one DerivativeEval for the encoded DerivativeEval.Request (the raw
     * function and up to 16 positions), reported through onExactEvaluated.
     */
    oneway void differentiate(String sessionId, long generation, long sourceRevision, in byte[] request,
        int budgetMillis, in ParcelFileDescriptor output);
    /**
     * math2/9, exact lane: writes one SolveEval for the encoded SolveEval.Request (the exact solution
     * set of a zero, extremum or crossing construction on an axis range), reported through onExactEvaluated.
     */
    oneway void solveExact(String sessionId, long generation, long sourceRevision, in byte[] request,
        int budgetMillis, in ParcelFileDescriptor output);
}
