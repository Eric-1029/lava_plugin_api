// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import java.io.*;
import java.util.*;

/**
 * Negotiated (math2/7) curve recognition and sampling for one raw input: parametric {@code (x(t), y(t))},
 * polar {@code r = f(θ)} or implicit {@code F(x, y) = G(x, y)}. The plugin recognizes the kind from the
 * text. Points are approximate (x, y) pairs in math coordinates; a point not connected to the previous
 * one starts a new run, so one result may hold several branches or closed loops and x need not increase.
 * Never a document format.
 */
public final class CurveResult {
    public static final int FORMAT = 1;
    public static final int MAX_POINTS = 16384;
    public static final int MAX_BYTES = 300 * 1024;
    public static final int READY = 0, UNSUPPORTED = 1, TIMEOUT = 2;
    /** UNKNOWN only with a failure status. */
    public static final int UNKNOWN = 0, PARAMETRIC = 1, POLAR = 2, IMPLICIT = 3;

    public final long revision, computeNanos;
    public final String inputHash, engine, parameter;
    public final int status, kind;
    public final double parameterMin, parameterMax, minX, maxX, minY, maxY;
    public final List<CurveBatch.Point> points;

    private static boolean bounded(double value) { return Double.isFinite(value) && Math.abs(value) <= 1e8; }

    /**
     * The parameter range applies to parametric and polar curves (|t| ≤ 1e6, span ≤ 1e6); the view and the
     * size of one screen pixel on each axis (math units, both positive) place and refine the samples.
     */
    public static void validateRequest(String input, double parameterMin, double parameterMax, double minX, double maxX,
            double minY, double maxY, double unitsPerPixelX, double unitsPerPixelY, int maxPoints, int budgetMillis) {
        if (input == null || input.isEmpty() || input.length() > MathProtocol.MAX_INPUT_CHARS
                || !Double.isFinite(parameterMin) || !Double.isFinite(parameterMax) || Math.abs(parameterMin) > 1e6
                || Math.abs(parameterMax) > 1e6 || parameterMin >= parameterMax
                || !bounded(minX) || !bounded(maxX) || !bounded(minY) || !bounded(maxY) || minX >= maxX || minY >= maxY
                || !(unitsPerPixelX > 0) || !(unitsPerPixelY > 0) || !Double.isFinite(unitsPerPixelX) || !Double.isFinite(unitsPerPixelY)
                || (maxX - minX) / unitsPerPixelX > 1e5 || (maxY - minY) / unitsPerPixelY > 1e5
                || maxPoints < 2 || maxPoints > MAX_POINTS || budgetMillis < 0 || budgetMillis > 2000)
            throw new IllegalArgumentException("Invalid curve request");
    }

    public CurveResult(long revision, String inputHash, String engine, int status, int kind, String parameter,
            double parameterMin, double parameterMax, double minX, double maxX, double minY, double maxY,
            long computeNanos, List<CurveBatch.Point> points) {
        if (revision < 0 || inputHash == null || inputHash.length() != 64 || engine == null || engine.isEmpty() || engine.length() > 128
                || status < READY || status > TIMEOUT || kind < UNKNOWN || kind > IMPLICIT || parameter == null
                || computeNanos < 0 || points == null || points.size() > MAX_POINTS
                || (status == READY) == (kind == UNKNOWN)
                || !(kind == PARAMETRIC ? parameter.equals("t") : kind == POLAR ? parameter.equals("θ") : parameter.isEmpty())
                || (status != READY && !points.isEmpty()))
            throw new IllegalArgumentException("Invalid curve result");
        CurveBatch.Point previous = null;
        for (CurveBatch.Point point : points) {
            if (!Double.isFinite(point.x) || !Double.isFinite(point.y) || (point.connected && previous == null))
                throw new IllegalArgumentException("Invalid curve points");
            previous = point;
        }
        this.revision = revision; this.inputHash = inputHash; this.engine = engine; this.status = status; this.kind = kind;
        this.parameter = parameter; this.parameterMin = parameterMin; this.parameterMax = parameterMax;
        this.minX = minX; this.maxX = maxX; this.minY = minY; this.maxY = maxY; this.computeNanos = computeNanos;
        this.points = Collections.unmodifiableList(new ArrayList<>(points));
    }

    public static String hashInput(String input) {
        return CurveBatch.hashExpression(input.length() + ":" + input + ":curve");
    }

    /** Rejects a result that is not for this input, revision and request ranges. */
    public void requireMatches(String input, long expectedRevision, double parameterMin, double parameterMax,
            double minX, double maxX, double minY, double maxY) {
        if (revision != expectedRevision || !inputHash.equals(hashInput(input))
                || Double.compare(this.parameterMin, parameterMin) != 0 || Double.compare(this.parameterMax, parameterMax) != 0
                || Double.compare(this.minX, minX) != 0 || Double.compare(this.maxX, maxX) != 0
                || Double.compare(this.minY, minY) != 0 || Double.compare(this.maxY, maxY) != 0)
            throw new IllegalStateException("Curve is for another input, revision or range");
    }

    /** Nothing is written when the result is over budget. */
    public void write(OutputStream output) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(bytes);
        data.writeInt(FORMAT); data.writeLong(revision); data.writeUTF(inputHash); data.writeUTF(engine);
        data.writeInt(status); data.writeInt(kind); data.writeUTF(parameter);
        data.writeDouble(parameterMin); data.writeDouble(parameterMax);
        data.writeDouble(minX); data.writeDouble(maxX); data.writeDouble(minY); data.writeDouble(maxY);
        data.writeLong(computeNanos); data.writeInt(points.size());
        for (CurveBatch.Point point : points) {
            data.writeDouble(point.x); data.writeDouble(point.y); data.writeBoolean(point.connected);
        }
        data.flush();
        if (bytes.size() > MAX_BYTES) throw new IOException("Curve exceeds byte budget");
        bytes.writeTo(output);
    }

    public static CurveResult read(InputStream input) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        while (bytes.size() <= MAX_BYTES) {
            int count = input.read(buffer, 0, Math.min(buffer.length, MAX_BYTES + 1 - bytes.size()));
            if (count < 0) break;
            bytes.write(buffer, 0, count);
        }
        if (bytes.size() > MAX_BYTES) throw new IOException("Curve exceeds byte budget");
        DataInputStream data = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        try {
            if (data.readInt() != FORMAT) throw new IOException("Unsupported curve format");
            long revision = data.readLong(); String hash = data.readUTF(), engine = data.readUTF();
            int status = data.readInt(), kind = data.readInt(); String parameter = data.readUTF();
            double parameterMin = data.readDouble(), parameterMax = data.readDouble();
            double minX = data.readDouble(), maxX = data.readDouble(), minY = data.readDouble(), maxY = data.readDouble();
            long nanos = data.readLong(); int count = data.readInt();
            if (count < 0 || count > MAX_POINTS) throw new IOException("Curve exceeds point budget");
            List<CurveBatch.Point> points = new ArrayList<>(count);
            for (int i = 0; i < count; i++) points.add(new CurveBatch.Point(data.readDouble(), data.readDouble(), data.readBoolean()));
            if (data.read() != -1) throw new IOException("Trailing curve data");
            return new CurveResult(revision, hash, engine, status, kind, parameter, parameterMin, parameterMax,
                    minX, maxX, minY, maxY, nanos, points);
        } catch (IllegalArgumentException | EOFException error) { throw new IOException("Invalid curve result", error); }
    }
}
