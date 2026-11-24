// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/**
 * Negotiated (math2/9) exact solution set of one host construction on an axis range: the zeros,
 * minima or maxima of a raw function, or its crossings with a line, a circle or a second function.
 * Kinds use the {@link GraphSolve} numbers. A line is given by two points (x0, y0, x1, y1) and a
 * circle by (cx, cy, r), each a {@link GeometryEval.Operand}, so a typed exact value stays exact.
 *
 * <p>When the plugin can reduce the equation to polynomial roots it answers READY with every
 * solution on the range ({@link #complete}) or with those it found ({@code complete == false}); each
 * solution's coordinates are {@link MathResult}s (Exact, or Approximate where the root has no closed
 * form in result format 1) with a residual. Axis values on the range where a solution of the reduced
 * equation is not in the function's domain are listed in {@link #excluded}. Equations it cannot
 * reduce (a transcendental function, an approximate operand) are UNSUPPORTED: hosts keep their
 * numerical candidates. This is never a document format and carries no object identity.
 */
public final class SolveEval {
    public static final int FORMAT = 1;
    public static final int MAX_SOLUTIONS = 64;
    public static final int MAX_EXCLUDED = 64;
    public static final int MAX_REQUEST_BYTES = 64 * 1024;
    public static final int MAX_RESULT_BYTES = 1_100_000;
    public static final int READY = 0, UNSUPPORTED = 1, TIMEOUT = 2;

    private static int operandCount(int kind) {
        switch (kind) {
            case GraphSolve.ZEROS: case GraphSolve.MINIMA: case GraphSolve.MAXIMA: case GraphSolve.FUNCTION: return 0;
            case GraphSolve.LINE: return 4;
            case GraphSolve.CIRCLE: return 3;
            default: return -1;
        }
    }

    public static final class Request {
        public final int kind;
        public final String input, defaultVariable, secondInput, secondVariable;
        public final double minAxis, maxAxis;
        public final List<GeometryEval.Operand> operands;

        /**
         * @param minAxis, maxAxis the range on {@code input}'s own axis (x for y = f(x), y for x = f(y)).
         * @param secondInput the second function for FUNCTION, otherwise empty.
         */
        public Request(int kind, String input, String defaultVariable, String secondInput, String secondVariable,
                double minAxis, double maxAxis, List<GeometryEval.Operand> operands) {
            if (operandCount(kind) < 0 || input == null || input.isEmpty() || input.length() > MathProtocol.MAX_INPUT_CHARS
                    || !("x".equals(defaultVariable) || "y".equals(defaultVariable))
                    || secondInput == null || secondInput.length() > MathProtocol.MAX_INPUT_CHARS
                    || (kind == GraphSolve.FUNCTION) == secondInput.isEmpty()
                    || !("x".equals(secondVariable) || "y".equals(secondVariable))
                    || !Double.isFinite(minAxis) || !Double.isFinite(maxAxis) || minAxis > maxAxis
                    || Math.abs(minAxis) > GraphSolve.MAX_COORDINATE || Math.abs(maxAxis) > GraphSolve.MAX_COORDINATE
                    || operands == null || operands.size() != operandCount(kind))
                throw new IllegalArgumentException("Invalid solve request");
            int chars = input.length() + secondInput.length();
            for (GeometryEval.Operand operand : operands) {
                Objects.requireNonNull(operand);
                if (operand.raw != null) chars += operand.raw.length();
            }
            if (chars > MathProtocol.MAX_TOTAL_INPUT_CHARS) throw new IllegalArgumentException("Solve request exceeds input budget");
            this.kind = kind; this.input = input; this.defaultVariable = defaultVariable;
            this.secondInput = secondInput; this.secondVariable = secondVariable;
            this.minAxis = minAxis; this.maxAxis = maxAxis;
            this.operands = Collections.unmodifiableList(new ArrayList<>(operands));
            encode();
        }

        public byte[] encode() {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream data = new DataOutputStream(bytes);
                data.writeInt(FORMAT); data.writeInt(kind); data.writeUTF(input); data.writeUTF(defaultVariable);
                data.writeUTF(secondInput); data.writeUTF(secondVariable); data.writeDouble(minAxis); data.writeDouble(maxAxis);
                data.writeInt(operands.size());
                for (GeometryEval.Operand operand : operands) operand.write(data);
                data.flush();
                if (bytes.size() > MAX_REQUEST_BYTES) throw new IllegalArgumentException("Solve request exceeds byte budget");
                return bytes.toByteArray();
            } catch (IOException error) { throw new AssertionError(error); }
        }

        public static Request decode(byte[] encoded) throws IOException {
            if (encoded == null || encoded.length > MAX_REQUEST_BYTES) throw new IOException("Solve request exceeds byte budget");
            DataInputStream data = new DataInputStream(new ByteArrayInputStream(encoded));
            if (data.readInt() != FORMAT) throw new IOException("Unsupported solve request format");
            int kind = data.readInt();
            String input = data.readUTF(), variable = data.readUTF(), second = data.readUTF(), secondVariable = data.readUTF();
            double min = data.readDouble(), max = data.readDouble();
            int count = data.readInt();
            if (count < 0 || count > 4) throw new IOException("Invalid operand count");
            List<GeometryEval.Operand> operands = new ArrayList<>(count);
            for (int i = 0; i < count; i++) operands.add(GeometryEval.Operand.read(data));
            if (data.read() != -1) throw new IOException("Trailing solve request data");
            try { return new Request(kind, input, variable, second, secondVariable, min, max, operands); }
            catch (IllegalArgumentException error) { throw new IOException("Invalid solve request", error); }
        }

        /** SHA-256 of the canonical encoding; the result and every MathResult in it carry it. */
        public String hash() {
            try {
                byte[] digest = MessageDigest.getInstance("SHA-256").digest(encode());
                StringBuilder value = new StringBuilder(64);
                for (byte b : digest) value.append(String.format(Locale.ROOT, "%02x", b & 255));
                return value.toString();
            } catch (NoSuchAlgorithmException error) { throw new AssertionError(error); }
        }

        @Override public boolean equals(Object other) {
            if (!(other instanceof Request)) return false;
            Request that = (Request) other;
            return kind == that.kind && input.equals(that.input) && defaultVariable.equals(that.defaultVariable)
                && secondInput.equals(that.secondInput) && secondVariable.equals(that.secondVariable)
                && Double.compare(minAxis, that.minAxis) == 0 && Double.compare(maxAxis, that.maxAxis) == 0 && operands.equals(that.operands);
        }
        @Override public int hashCode() { return Objects.hash(kind, input, defaultVariable, secondInput, secondVariable, minAxis, maxAxis, operands); }
    }

    /**
     * One solution: the plane point (x, y), each Exact or Approximate, and the residual |lhs − rhs|
     * of the unreduced equation at the point's machine value (|f′| for an extremum).
     */
    public static final class Solution {
        public final MathResult x, y;
        public final double residual;
        public Solution(MathResult x, MathResult y, double residual) {
            if (x == null || y == null || !Double.isFinite(residual) || residual < 0) throw new IllegalArgumentException("Invalid solution");
            for (MathResult result : Arrays.asList(x, y))
                if (result.status != MathResult.Status.EXACT && result.status != MathResult.Status.APPROXIMATE)
                    throw new IllegalArgumentException("A solution has real coordinates");
            this.x = x; this.y = y; this.residual = residual;
        }
    }

    public final long revision, computeNanos;
    public final String requestHash, engine;
    public final int status, orientation;
    /** Every solution on the range is listed (not only those found). */
    public final boolean complete;
    public final List<Solution> solutions;
    /** Axis values on the range excluded because the function is undefined there (the domain conditions). */
    public final List<MathResult> excluded;

    public SolveEval(long revision, String requestHash, String engine, int status, int orientation, boolean complete,
            long computeNanos, List<Solution> solutions, List<MathResult> excluded) {
        if (revision < 0 || requestHash == null || !requestHash.matches("[0-9a-f]{64}") || engine == null || engine.isEmpty()
                || engine.length() > 80 || status < READY || status > TIMEOUT
                || (orientation != GraphResult.Y_OF_X && orientation != GraphResult.X_OF_Y) || computeNanos < 0
                || solutions == null || solutions.size() > MAX_SOLUTIONS || excluded == null || excluded.size() > MAX_EXCLUDED
                || (status != READY && (complete || !solutions.isEmpty() || !excluded.isEmpty())))
            throw new IllegalArgumentException("Invalid solve result");
        List<MathResult> all = new ArrayList<>(excluded);
        for (Solution solution : solutions) { all.add(solution.x); all.add(solution.y); }
        for (MathResult result : all)
            if (!result.inputHash.equals(requestHash) || result.revision != revision || !result.engine.equals(engine))
                throw new IllegalArgumentException("Mixed solve result identity");
        for (MathResult result : excluded)
            if (result.status != MathResult.Status.EXACT && result.status != MathResult.Status.APPROXIMATE)
                throw new IllegalArgumentException("An excluded value is real");
        this.revision = revision; this.requestHash = requestHash; this.engine = engine; this.status = status;
        this.orientation = orientation; this.complete = complete; this.computeNanos = computeNanos;
        this.solutions = Collections.unmodifiableList(new ArrayList<>(solutions));
        this.excluded = Collections.unmodifiableList(new ArrayList<>(excluded));
    }

    /** Rejects a result that is not for this request and revision. */
    public void requireMatches(Request request, long expectedRevision) {
        if (revision != expectedRevision || !requestHash.equals(request.hash()))
            throw new IllegalArgumentException("Solve result does not match its request");
    }

    private static void writeResult(DataOutputStream data, MathResult result) throws IOException {
        ByteArrayOutputStream item = new ByteArrayOutputStream(); result.write(item);
        data.writeInt(item.size()); item.writeTo(data);
    }

    private static MathResult readResult(DataInputStream data) throws IOException {
        int length = data.readInt();
        if (length < 1 || length > MathResult.MAX_BYTES) throw new IOException("Invalid solve output length");
        byte[] bytes = new byte[length]; data.readFully(bytes);
        return MathResult.read(new ByteArrayInputStream(bytes));
    }

    public void write(OutputStream output) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(bytes);
        data.writeInt(FORMAT); data.writeLong(revision); data.writeUTF(requestHash); data.writeUTF(engine);
        data.writeInt(status); data.writeInt(orientation); data.writeBoolean(complete); data.writeLong(computeNanos);
        data.writeInt(solutions.size());
        for (Solution solution : solutions) { writeResult(data, solution.x); writeResult(data, solution.y); data.writeDouble(solution.residual); }
        data.writeInt(excluded.size());
        for (MathResult result : excluded) writeResult(data, result);
        data.flush();
        if (bytes.size() > MAX_RESULT_BYTES) throw new IOException("Solve result exceeds byte budget");
        bytes.writeTo(output);
        output.flush();
    }

    public static SolveEval read(InputStream input) throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        while (raw.size() <= MAX_RESULT_BYTES) {
            int count = input.read(buffer, 0, Math.min(buffer.length, MAX_RESULT_BYTES + 1 - raw.size()));
            if (count < 0) break;
            raw.write(buffer, 0, count);
        }
        if (raw.size() > MAX_RESULT_BYTES) throw new IOException("Solve result exceeds byte budget");
        DataInputStream data = new DataInputStream(new ByteArrayInputStream(raw.toByteArray()));
        try {
            if (data.readInt() != FORMAT) throw new IOException("Unsupported solve result format");
            long revision = data.readLong(); String hash = data.readUTF(), engine = data.readUTF();
            int status = data.readInt(), orientation = data.readInt(); boolean complete = data.readBoolean(); long nanos = data.readLong();
            int count = data.readInt();
            if (count < 0 || count > MAX_SOLUTIONS) throw new IOException("Invalid solution count");
            List<Solution> solutions = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                MathResult x = readResult(data), y = readResult(data);
                solutions.add(new Solution(x, y, data.readDouble()));
            }
            int excludedCount = data.readInt();
            if (excludedCount < 0 || excludedCount > MAX_EXCLUDED) throw new IOException("Invalid excluded count");
            List<MathResult> excluded = new ArrayList<>(excludedCount);
            for (int i = 0; i < excludedCount; i++) excluded.add(readResult(data));
            if (data.read() != -1) throw new IOException("Trailing solve result data");
            return new SolveEval(revision, hash, engine, status, orientation, complete, nanos, solutions, excluded);
        } catch (IllegalArgumentException | NullPointerException error) { throw new IOException("Invalid solve result", error); }
    }
}
