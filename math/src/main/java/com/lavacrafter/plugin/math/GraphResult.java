// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import java.io.*;
import java.util.*;

/** Negotiated function preparation and approximate contours; never a document format. */
public final class GraphResult {
    public static final int FORMAT = 1;
    public static final int MAX_SAMPLES = 16384;
    public static final int MAX_BYTES = 300 * 1024;
    public static final int READY = 0, UNSUPPORTED = 1, TIMEOUT = 2;
    public static final int Y_OF_X = 1, X_OF_Y = 2;
    public final long revision;
    public final String inputHash, engine, expression, variable;
    public final int status, orientation;
    public final double minAxis, maxAxis, minValue, maxValue, domainMin, domainMax;
    public final long computeNanos;
    public final List<CurveBatch.Point> points;

    public static void validateRequest(String input, String variable, double minAxis, double maxAxis,
            double minValue, double maxValue, double domainMin, double domainMax, int count, int budgetMillis) {
        if (input == null || input.length() > MathProtocol.MAX_INPUT_CHARS || !("x".equals(variable) || "y".equals(variable))
                || count < 2 || count > MAX_SAMPLES || budgetMillis < 0 || budgetMillis > 2000)
            throw new IllegalArgumentException("Invalid graph request");
        validateRanges(minAxis, maxAxis, minValue, maxValue, domainMin, domainMax);
    }

    private static boolean bounded(double value) { return Double.isFinite(value) && Math.abs(value) <= 1e8; }
    private static void validateRanges(double minAxis, double maxAxis, double minValue, double maxValue,
            double domainMin, double domainMax) {
        if (!bounded(minAxis) || !bounded(maxAxis) || !bounded(minValue) || !bounded(maxValue)
                || minAxis >= maxAxis || minValue >= maxValue
                || (!Double.isNaN(domainMin) && !bounded(domainMin)) || (!Double.isNaN(domainMax) && !bounded(domainMax))
                || (!Double.isNaN(domainMin) && !Double.isNaN(domainMax) && domainMin > domainMax))
            throw new IllegalArgumentException("Invalid graph ranges");
    }

    public GraphResult(long revision, String inputHash, String engine, int status, String expression, String variable,
            int orientation, double minAxis, double maxAxis, double minValue, double maxValue, double domainMin,
            double domainMax, long computeNanos, List<CurveBatch.Point> points) {
        validateRanges(minAxis, maxAxis, minValue, maxValue, domainMin, domainMax);
        if (revision < 0 || computeNanos < 0 || !inputHash.matches("[0-9a-f]{64}") || engine.isEmpty() || engine.length() > 80
                || status < READY || status > TIMEOUT || expression.length() > MathProtocol.MAX_INPUT_CHARS
                || !(variable.equals("x") || variable.equals("y")) || (orientation != Y_OF_X && orientation != X_OF_Y)
                || (status == READY ? expression.isEmpty() || points.size() < 2 || points.size() > MAX_SAMPLES
                                    : !points.isEmpty() || !expression.isEmpty()))
            throw new IllegalArgumentException("Invalid graph result");
        CurveBatch.Point previous = null;
        for (CurveBatch.Point point : points) {
            if (!Double.isFinite(point.x) || Double.isInfinite(point.y) || point.x < minAxis || point.x > maxAxis
                    || (previous != null && point.x <= previous.x)
                    || (point.connected && (previous == null || !Double.isFinite(previous.y) || !Double.isFinite(point.y)))
                    || ((!Double.isNaN(domainMin) && point.x < domainMin || !Double.isNaN(domainMax) && point.x > domainMax)
                        && !Double.isNaN(point.y)))
                throw new IllegalArgumentException("Invalid graph samples");
            previous = point;
        }
        this.revision = revision; this.inputHash = inputHash; this.engine = engine; this.status = status;
        this.expression = expression; this.variable = variable; this.orientation = orientation;
        this.minAxis = minAxis; this.maxAxis = maxAxis; this.minValue = minValue; this.maxValue = maxValue;
        this.domainMin = domainMin; this.domainMax = domainMax; this.computeNanos = computeNanos;
        this.points = Collections.unmodifiableList(new ArrayList<>(points));
    }

    public static String hashInput(String input, String defaultVariable) {
        return CurveBatch.hashExpression(input.length() + ":" + input + ":" + defaultVariable);
    }

    /** Nothing is written when the graph is over budget. */
    public void write(OutputStream output) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(bytes);
        data.writeInt(FORMAT); data.writeLong(revision); data.writeUTF(inputHash); data.writeUTF(engine);
        data.writeInt(status); data.writeUTF(expression); data.writeUTF(variable); data.writeInt(orientation);
        data.writeDouble(minAxis); data.writeDouble(maxAxis); data.writeDouble(minValue); data.writeDouble(maxValue);
        data.writeDouble(domainMin); data.writeDouble(domainMax); data.writeLong(computeNanos); data.writeInt(points.size());
        for (CurveBatch.Point point : points) {
            data.writeDouble(point.x); data.writeDouble(point.y); data.writeBoolean(point.connected);
        }
        data.flush();
        if (bytes.size() > MAX_BYTES) throw new IOException("Graph exceeds byte budget");
        bytes.writeTo(output);
    }

    public static GraphResult read(InputStream input) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        while (bytes.size() <= MAX_BYTES) {
            int count = input.read(buffer, 0, Math.min(buffer.length, MAX_BYTES + 1 - bytes.size()));
            if (count < 0) break;
            bytes.write(buffer, 0, count);
        }
        if (bytes.size() > MAX_BYTES) throw new IOException("Graph exceeds byte budget");
        DataInputStream data = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        if (data.readInt() != FORMAT) throw new IOException("Unsupported graph format");
        long revision = data.readLong(); String hash = data.readUTF(), engine = data.readUTF();
        int status = data.readInt(); String expression = data.readUTF(), variable = data.readUTF(); int orientation = data.readInt();
        double minAxis = data.readDouble(), maxAxis = data.readDouble(), minValue = data.readDouble(), maxValue = data.readDouble();
        double domainMin = data.readDouble(), domainMax = data.readDouble(); long nanos = data.readLong(); int count = data.readInt();
        if (count < 0 || count > MAX_SAMPLES) throw new IOException("Graph exceeds point budget");
        List<CurveBatch.Point> points = new ArrayList<>(count);
        for (int i = 0; i < count; i++) points.add(new CurveBatch.Point(data.readDouble(), data.readDouble(), data.readBoolean()));
        if (data.read() != -1) throw new IOException("Trailing graph data");
        try {
            return new GraphResult(revision, hash, engine, status, expression, variable, orientation,
                    minAxis, maxAxis, minValue, maxValue, domainMin, domainMax, nanos, points);
        } catch (IllegalArgumentException error) { throw new IOException("Invalid graph result", error); }
    }
}
