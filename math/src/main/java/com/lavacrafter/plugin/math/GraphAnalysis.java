// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import java.io.*;
import java.util.*;

/**
 * Negotiated (math2/6) real-domain analysis of one raw function: the conditions on its variable
 * (x ≠ 1, x ≥ 2, …) and its removable holes with exact coordinates. Values are exact MathResult1
 * trees with a separate double; the result is derived from the raw input only (no viewport) and is
 * never a document format. When {@link #complete} is false some restrictions were not found
 * (for example a trigonometric denominator); the listed ones are still correct.
 */
public final class GraphAnalysis {
    public static final int FORMAT = 1;
    public static final int MAX_CONDITIONS = 16;
    public static final int MAX_HOLES = 16;
    public static final int MAX_BYTES = 64 * 1024;
    public static final int READY = 0, UNSUPPORTED = 1, TIMEOUT = 2;
    public static final int NOT_EQUAL = 1, GREATER = 2, GREATER_EQUAL = 3, LESS = 4, LESS_EQUAL = 5;

    /** variable (relation) bound. */
    public static final class Condition {
        public final int relation;
        public final MathValue bound;
        public final double approximate;
        public Condition(int relation, MathValue bound, double approximate) {
            if (relation < NOT_EQUAL || relation > LESS_EQUAL || bound == null || bound.hasDecimal() || !Double.isFinite(approximate))
                throw new IllegalArgumentException("Invalid condition");
            this.relation = relation; this.bound = bound; this.approximate = approximate;
        }
        @Override public boolean equals(Object o) {
            return o instanceof Condition && ((Condition) o).relation == relation && ((Condition) o).bound.equals(bound)
                && Double.compare(((Condition) o).approximate, approximate) == 0;
        }
        @Override public int hashCode() { return Objects.hash(relation, bound, approximate); }
    }

    /** A removable hole: the function is undefined at axis but tends to value there. */
    public static final class Hole {
        public final MathValue axis, value;
        public final double axisApproximate, valueApproximate;
        public Hole(MathValue axis, MathValue value, double axisApproximate, double valueApproximate) {
            if (axis == null || value == null || axis.hasDecimal() || value.hasDecimal()
                    || !Double.isFinite(axisApproximate) || !Double.isFinite(valueApproximate))
                throw new IllegalArgumentException("Invalid hole");
            this.axis = axis; this.value = value; this.axisApproximate = axisApproximate; this.valueApproximate = valueApproximate;
        }
        @Override public boolean equals(Object o) {
            if (!(o instanceof Hole)) return false;
            Hole h = (Hole) o;
            return h.axis.equals(axis) && h.value.equals(value) && Double.compare(h.axisApproximate, axisApproximate) == 0
                && Double.compare(h.valueApproximate, valueApproximate) == 0;
        }
        @Override public int hashCode() { return Objects.hash(axis, value, axisApproximate, valueApproximate); }
    }

    public final long revision, computeNanos;
    public final String inputHash, engine, variable;
    public final int status, orientation;
    public final boolean complete;
    public final List<Condition> conditions;
    public final List<Hole> holes;

    public GraphAnalysis(long revision, String inputHash, String engine, int status, String variable, int orientation,
            boolean complete, long computeNanos, List<Condition> conditions, List<Hole> holes) {
        if (revision < 0 || inputHash == null || inputHash.length() != 64 || engine == null || engine.isEmpty() || engine.length() > 128
                || status < READY || status > TIMEOUT || !("x".equals(variable) || "y".equals(variable))
                || (orientation != GraphResult.Y_OF_X && orientation != GraphResult.X_OF_Y) || computeNanos < 0
                || conditions == null || conditions.size() > MAX_CONDITIONS || holes == null || holes.size() > MAX_HOLES
                || (status != READY && (!conditions.isEmpty() || !holes.isEmpty() || complete)))
            throw new IllegalArgumentException("Invalid graph analysis");
        this.revision = revision; this.inputHash = inputHash; this.engine = engine; this.status = status;
        this.variable = variable; this.orientation = orientation; this.complete = complete; this.computeNanos = computeNanos;
        this.conditions = Collections.unmodifiableList(new ArrayList<>(conditions));
        this.holes = Collections.unmodifiableList(new ArrayList<>(holes));
    }

    /** Rejects an analysis that is not for this input, default variable and revision. */
    public void requireMatches(String input, String defaultVariable, long expectedRevision) {
        if (revision != expectedRevision || !inputHash.equals(GraphResult.hashInput(input, defaultVariable)))
            throw new IllegalStateException("Analysis is for another input or revision");
    }

    /** Nothing is written when the analysis is over budget. */
    public void write(OutputStream output) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(bytes);
        data.writeInt(FORMAT); data.writeLong(revision); data.writeUTF(inputHash); data.writeUTF(engine);
        data.writeInt(status); data.writeUTF(variable); data.writeInt(orientation); data.writeBoolean(complete);
        data.writeLong(computeNanos); data.writeInt(conditions.size());
        for (Condition c : conditions) { data.writeInt(c.relation); MathResult.writeNode(data, c.bound); data.writeDouble(c.approximate); }
        data.writeInt(holes.size());
        for (Hole h : holes) {
            MathResult.writeNode(data, h.axis); MathResult.writeNode(data, h.value);
            data.writeDouble(h.axisApproximate); data.writeDouble(h.valueApproximate);
        }
        data.flush();
        if (bytes.size() > MAX_BYTES) throw new IOException("Analysis exceeds byte budget");
        bytes.writeTo(output);
    }

    public static GraphAnalysis read(InputStream input) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        while (bytes.size() <= MAX_BYTES) {
            int count = input.read(buffer, 0, Math.min(buffer.length, MAX_BYTES + 1 - bytes.size()));
            if (count < 0) break;
            bytes.write(buffer, 0, count);
        }
        if (bytes.size() > MAX_BYTES) throw new IOException("Analysis exceeds byte budget");
        DataInputStream data = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        try {
            if (data.readInt() != FORMAT) throw new IOException("Unsupported analysis format");
            long revision = data.readLong(); String hash = data.readUTF(), engine = data.readUTF();
            int status = data.readInt(); String variable = data.readUTF(); int orientation = data.readInt();
            boolean complete = data.readBoolean(); long nanos = data.readLong();
            int n = data.readInt();
            if (n < 0 || n > MAX_CONDITIONS) throw new IOException("Invalid condition count");
            List<Condition> conditions = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                int relation = data.readInt();
                conditions.add(new Condition(relation, MathResult.readNode(data, 0, new int[1]), data.readDouble()));
            }
            int h = data.readInt();
            if (h < 0 || h > MAX_HOLES) throw new IOException("Invalid hole count");
            List<Hole> holes = new ArrayList<>(h);
            for (int i = 0; i < h; i++) {
                MathValue axis = MathResult.readNode(data, 0, new int[1]), value = MathResult.readNode(data, 0, new int[1]);
                holes.add(new Hole(axis, value, data.readDouble(), data.readDouble()));
            }
            if (data.read() != -1) throw new IOException("Trailing analysis data");
            return new GraphAnalysis(revision, hash, engine, status, variable, orientation, complete, nanos, conditions, holes);
        } catch (IllegalArgumentException | NullPointerException error) { throw new IOException("Invalid graph analysis", error); }
    }
}
