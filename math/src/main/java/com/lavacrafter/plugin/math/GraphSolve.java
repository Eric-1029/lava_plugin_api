// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/**
 * Negotiated (math2/4) bounded function solving: roots, extrema, crossings and point values of raw
 * functions on host-chosen axis ranges. Results are approximate numerical candidates for host
 * constructions; they are never a document format and carry no object, widget or layout identity.
 */
public final class GraphSolve {
    public static final int FORMAT = 1;
    public static final int MAX_PROBLEMS = 16;
    public static final int MAX_POINTS = 1024;
    public static final int MAX_TOTAL_POINTS = 4096;
    public static final int MAX_VALUES = 64;
    public static final int MAX_REQUEST_BYTES = 40 * 1024;
    public static final int MAX_RESULT_BYTES = 80 * 1024;
    public static final double MAX_COORDINATE = 1e8;

    /** Roots of f on [minAxis, maxAxis] (a single axis value when equal); points are (x, y) on f. */
    public static final int ZEROS = 1;
    /** Local minima of f; points are (x, y) on f. */
    public static final int MINIMA = 2;
    /** Local maxima of f; points are (x, y) on f. */
    public static final int MAXIMA = 3;
    /** Crossings of f with the infinite line through (x0, y0) with direction (dx, dy). */
    public static final int LINE = 4;
    /** Crossings of f with the circle (cx, cy, r). */
    public static final int CIRCLE = 5;
    /**
     * Crossings of f with a second function g. With equal orientations both are sampled on the same
     * axis. Otherwise f must be Y_OF_X and g X_OF_Y; params are g's own axis gate (gateMin, gateMax).
     */
    public static final int FUNCTION = 6;
    /** Values of f at the listed independent-axis values; points are (axis, value), value may be NaN. */
    public static final int VALUES = 7;

    public static final int READY = 0, UNSUPPORTED = 1, TIMEOUT = 2;

    public static final class Problem {
        public final int kind;
        public final String input, variable, secondInput, secondVariable;
        public final double minAxis, maxAxis;
        public final double[] params;

        public Problem(int kind, String input, String variable, String secondInput, String secondVariable,
                double minAxis, double maxAxis, double[] params) {
            this.kind = kind; this.input = input; this.variable = variable;
            this.secondInput = secondInput; this.secondVariable = secondVariable;
            this.minAxis = minAxis; this.maxAxis = maxAxis; this.params = params.clone();
            validate();
        }

        private void validate() {
            if (kind < ZEROS || kind > VALUES || input == null || input.isEmpty() || input.length() > MathProtocol.MAX_INPUT_CHARS
                    || !variableOk(variable) || secondInput == null || secondVariable == null)
                throw new IllegalArgumentException("Invalid solve problem");
            boolean second = kind == FUNCTION;
            if (second ? secondInput.isEmpty() || secondInput.length() > MathProtocol.MAX_INPUT_CHARS || !variableOk(secondVariable)
                       : !secondInput.isEmpty() || !secondVariable.isEmpty())
                throw new IllegalArgumentException("Invalid second function");
            for (double value : params) if (!bounded(value)) throw new IllegalArgumentException("Invalid solve parameters");
            int expected;
            switch (kind) {
                case LINE: expected = 4; break;
                case CIRCLE: expected = 3; break;
                case FUNCTION: expected = 2; break;
                case VALUES: expected = -1; break;
                default: expected = 0;
            }
            if (kind == VALUES) {
                if (params.length < 1 || params.length > MAX_VALUES || !Double.isNaN(minAxis) || !Double.isNaN(maxAxis))
                    throw new IllegalArgumentException("Invalid value request");
                return;
            }
            if (params.length != expected || !bounded(minAxis) || !bounded(maxAxis) || !(minAxis <= maxAxis))
                throw new IllegalArgumentException("Invalid solve range");
            if (kind == LINE && params[2] == 0 && params[3] == 0) throw new IllegalArgumentException("Degenerate line");
            if (kind == CIRCLE && !(params[2] > 0)) throw new IllegalArgumentException("Invalid circle");
            if (kind == FUNCTION && !(params[0] <= params[1])) throw new IllegalArgumentException("Invalid gate");
        }

        void write(DataOutputStream data) throws IOException {
            data.writeInt(kind); data.writeUTF(input); data.writeUTF(variable);
            data.writeUTF(secondInput); data.writeUTF(secondVariable);
            data.writeDouble(minAxis); data.writeDouble(maxAxis);
            data.writeInt(params.length);
            for (double value : params) data.writeDouble(value);
        }

        static Problem read(DataInputStream data) throws IOException {
            int kind = data.readInt();
            String input = data.readUTF(), variable = data.readUTF(), secondInput = data.readUTF(), secondVariable = data.readUTF();
            double minAxis = data.readDouble(), maxAxis = data.readDouble();
            int count = data.readInt();
            if (count < 0 || count > MAX_VALUES) throw new IOException("Invalid parameter count");
            double[] params = new double[count];
            for (int i = 0; i < count; i++) params[i] = data.readDouble();
            try { return new Problem(kind, input, variable, secondInput, secondVariable, minAxis, maxAxis, params); }
            catch (IllegalArgumentException error) { throw new IOException("Invalid solve problem", error); }
        }

        /** SHA-256 of this problem's canonical encoding; echoed in its result. */
        public String hash() {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream data = new DataOutputStream(bytes);
                write(data); data.flush();
                return hex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
            } catch (IOException | NoSuchAlgorithmException error) { throw new AssertionError(error); }
        }

        @Override public boolean equals(Object other) {
            if (!(other instanceof Problem)) return false;
            Problem that = (Problem) other;
            return kind == that.kind && input.equals(that.input) && variable.equals(that.variable)
                    && secondInput.equals(that.secondInput) && secondVariable.equals(that.secondVariable)
                    && Double.compare(minAxis, that.minAxis) == 0 && Double.compare(maxAxis, that.maxAxis) == 0
                    && Arrays.equals(params, that.params);
        }
        @Override public int hashCode() {
            return Objects.hash(kind, input, variable, secondInput, secondVariable, minAxis, maxAxis) * 31 + Arrays.hashCode(params);
        }
    }

    public static final class Request {
        public final List<Problem> problems;
        public Request(List<Problem> problems) {
            if (problems == null || problems.isEmpty() || problems.size() > MAX_PROBLEMS)
                throw new IllegalArgumentException("Invalid problem count");
            int total = 0;
            for (Problem problem : problems) total += problem.input.length() + problem.secondInput.length();
            if (total > MathProtocol.MAX_TOTAL_INPUT_CHARS) throw new IllegalArgumentException("Solve request exceeds input budget");
            this.problems = Collections.unmodifiableList(new ArrayList<>(problems));
        }

        public byte[] encode() {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream data = new DataOutputStream(bytes);
                data.writeInt(FORMAT); data.writeInt(problems.size());
                for (Problem problem : problems) problem.write(data);
                data.flush();
                if (bytes.size() > MAX_REQUEST_BYTES) throw new IllegalArgumentException("Solve request exceeds byte budget");
                return bytes.toByteArray();
            } catch (IOException error) { throw new AssertionError(error); }
        }

        public static Request decode(byte[] encoded) throws IOException {
            if (encoded == null || encoded.length > MAX_REQUEST_BYTES) throw new IOException("Solve request exceeds byte budget");
            DataInputStream data = new DataInputStream(new ByteArrayInputStream(encoded));
            if (data.readInt() != FORMAT) throw new IOException("Unsupported solve request format");
            int count = data.readInt();
            if (count < 1 || count > MAX_PROBLEMS) throw new IOException("Invalid problem count");
            List<Problem> problems = new ArrayList<>(count);
            for (int i = 0; i < count; i++) problems.add(Problem.read(data));
            if (data.read() != -1) throw new IOException("Trailing solve request data");
            try { return new Request(problems); }
            catch (IllegalArgumentException error) { throw new IOException("Invalid solve request", error); }
        }
    }

    public static final class Solution {
        public final int status, orientation;
        public final String problemHash;
        /** Math (x, y) candidates, or (axis, value) pairs for VALUES. */
        public final List<CurveBatch.Point> points;

        public Solution(int status, String problemHash, int orientation, List<CurveBatch.Point> points) {
            if (status < READY || status > TIMEOUT || problemHash == null || !problemHash.matches("[0-9a-f]{64}")
                    || points == null || points.size() > MAX_POINTS
                    || (status == READY ? orientation != GraphResult.Y_OF_X && orientation != GraphResult.X_OF_Y
                                        : orientation != 0 || !points.isEmpty()))
                throw new IllegalArgumentException("Invalid solution");
            this.status = status; this.problemHash = problemHash; this.orientation = orientation;
            this.points = Collections.unmodifiableList(new ArrayList<>(points));
        }
    }

    public static final class Result {
        public final long revision, computeNanos;
        public final String engine;
        public final List<Solution> solutions;

        public Result(long revision, String engine, long computeNanos, List<Solution> solutions) {
            if (revision < 0 || computeNanos < 0 || engine == null || engine.isEmpty() || engine.length() > 80
                    || solutions == null || solutions.isEmpty() || solutions.size() > MAX_PROBLEMS)
                throw new IllegalArgumentException("Invalid solve result");
            int total = 0;
            for (Solution solution : solutions) total += solution.points.size();
            if (total > MAX_TOTAL_POINTS) throw new IllegalArgumentException("Solve result exceeds point budget");
            this.revision = revision; this.engine = engine; this.computeNanos = computeNanos;
            this.solutions = Collections.unmodifiableList(new ArrayList<>(solutions));
        }

        /** Rejects results whose order, kinds or values do not match the request that produced them. */
        public void requireMatches(Request request, long expectedRevision) {
            if (revision != expectedRevision || solutions.size() != request.problems.size())
                throw new IllegalArgumentException("Solve result does not match its request");
            for (int i = 0; i < solutions.size(); i++) {
                Problem problem = request.problems.get(i);
                Solution solution = solutions.get(i);
                if (!solution.problemHash.equals(problem.hash())) throw new IllegalArgumentException("Solve result order mismatch");
                if (solution.status != READY) continue;
                if (problem.kind == VALUES) {
                    if (solution.points.size() != problem.params.length) throw new IllegalArgumentException("Value count mismatch");
                    for (int j = 0; j < solution.points.size(); j++) {
                        CurveBatch.Point point = solution.points.get(j);
                        if (Double.compare(point.x, problem.params[j]) != 0 || Double.isInfinite(point.y))
                            throw new IllegalArgumentException("Value result mismatch");
                    }
                } else for (CurveBatch.Point point : solution.points) {
                    if (!bounded(point.x) || !bounded(point.y)) throw new IllegalArgumentException("Solve point out of bounds");
                }
            }
        }

        public void write(OutputStream output) throws IOException {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream data = new DataOutputStream(bytes);
            data.writeInt(FORMAT); data.writeLong(revision); data.writeUTF(engine); data.writeLong(computeNanos);
            data.writeInt(solutions.size());
            for (Solution solution : solutions) {
                data.writeInt(solution.status); data.writeUTF(solution.problemHash); data.writeInt(solution.orientation);
                data.writeInt(solution.points.size());
                for (CurveBatch.Point point : solution.points) { data.writeDouble(point.x); data.writeDouble(point.y); }
            }
            data.flush();
            if (bytes.size() > MAX_RESULT_BYTES) throw new IOException("Solve result exceeds byte budget");
            bytes.writeTo(output);
            output.flush();
        }

        public static Result read(InputStream input) throws IOException {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            while (bytes.size() <= MAX_RESULT_BYTES) {
                int count = input.read(buffer, 0, Math.min(buffer.length, MAX_RESULT_BYTES + 1 - bytes.size()));
                if (count < 0) break;
                bytes.write(buffer, 0, count);
            }
            if (bytes.size() > MAX_RESULT_BYTES) throw new IOException("Solve result exceeds byte budget");
            DataInputStream data = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
            if (data.readInt() != FORMAT) throw new IOException("Unsupported solve result format");
            long revision = data.readLong(); String engine = data.readUTF(); long nanos = data.readLong();
            int count = data.readInt();
            if (count < 1 || count > MAX_PROBLEMS) throw new IOException("Invalid solution count");
            List<Solution> solutions = new ArrayList<>(count);
            try {
                for (int i = 0; i < count; i++) {
                    int status = data.readInt(); String hash = data.readUTF(); int orientation = data.readInt();
                    int points = data.readInt();
                    if (points < 0 || points > MAX_POINTS) throw new IOException("Invalid point count");
                    List<CurveBatch.Point> list = new ArrayList<>(points);
                    for (int j = 0; j < points; j++) {
                        double x = data.readDouble(), y = data.readDouble();
                        if (!Double.isFinite(x) || Double.isInfinite(y)) throw new IOException("Invalid solve point");
                        list.add(new CurveBatch.Point(x, y, false));
                    }
                    solutions.add(new Solution(status, hash, orientation, list));
                }
                if (data.read() != -1) throw new IOException("Trailing solve result data");
                return new Result(revision, engine, nanos, solutions);
            } catch (IllegalArgumentException error) { throw new IOException("Invalid solve result", error); }
        }
    }

    private static boolean variableOk(String variable) { return "x".equals(variable) || "y".equals(variable); }
    private static boolean bounded(double value) { return Double.isFinite(value) && Math.abs(value) <= MAX_COORDINATE; }
    private static String hex(byte[] digest) {
        StringBuilder value = new StringBuilder(64);
        for (byte b : digest) value.append(String.format(Locale.ROOT, "%02x", b & 255));
        return value.toString();
    }
    private GraphSolve() {}
}
