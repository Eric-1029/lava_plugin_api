// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/**
 * Negotiated (math2/8) derivative of one raw function: its exact derivative as raw text in the same
 * function dialect, and at each requested position the function's value and slope as exact
 * {@link MathResult}s when Core can give them. Positions are {@link GeometryEval.Operand}s (a typed
 * scalar input, an exact value from an earlier result, or a host double that makes the outputs
 * approximate). This is never a document format and carries no object identity.
 */
public final class DerivativeEval {
    public static final int FORMAT = 1;
    public static final int MAX_POSITIONS = 16;
    public static final int MAX_REQUEST_BYTES = 64 * 1024;
    public static final int MAX_RESULT_BYTES = 1_100_000;
    public static final int READY = 0, UNSUPPORTED = 1, TIMEOUT = 2;

    public static final class Request {
        public final String input, defaultVariable;
        public final List<GeometryEval.Operand> positions;

        public Request(String input, String defaultVariable, List<GeometryEval.Operand> positions) {
            if (input == null || input.isEmpty() || input.length() > MathProtocol.MAX_INPUT_CHARS
                    || !("x".equals(defaultVariable) || "y".equals(defaultVariable))
                    || positions == null || positions.size() > MAX_POSITIONS)
                throw new IllegalArgumentException("Invalid derivative request");
            int chars = input.length();
            for (GeometryEval.Operand position : positions) {
                Objects.requireNonNull(position);
                if (position.raw != null) chars += position.raw.length();
            }
            if (chars > MathProtocol.MAX_TOTAL_INPUT_CHARS) throw new IllegalArgumentException("Derivative request exceeds input budget");
            this.input = input; this.defaultVariable = defaultVariable;
            this.positions = Collections.unmodifiableList(new ArrayList<>(positions));
            encode();
        }

        public byte[] encode() {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream data = new DataOutputStream(bytes);
                data.writeInt(FORMAT); data.writeUTF(input); data.writeUTF(defaultVariable); data.writeInt(positions.size());
                for (GeometryEval.Operand position : positions) position.write(data);
                data.flush();
                if (bytes.size() > MAX_REQUEST_BYTES) throw new IllegalArgumentException("Derivative request exceeds byte budget");
                return bytes.toByteArray();
            } catch (IOException error) { throw new AssertionError(error); }
        }

        public static Request decode(byte[] encoded) throws IOException {
            if (encoded == null || encoded.length > MAX_REQUEST_BYTES) throw new IOException("Derivative request exceeds byte budget");
            DataInputStream data = new DataInputStream(new ByteArrayInputStream(encoded));
            if (data.readInt() != FORMAT) throw new IOException("Unsupported derivative request format");
            String input = data.readUTF(), variable = data.readUTF();
            int count = data.readInt();
            if (count < 0 || count > MAX_POSITIONS) throw new IOException("Invalid position count");
            List<GeometryEval.Operand> positions = new ArrayList<>(count);
            for (int i = 0; i < count; i++) positions.add(GeometryEval.Operand.read(data));
            if (data.read() != -1) throw new IOException("Trailing derivative request data");
            try { return new Request(input, variable, positions); }
            catch (IllegalArgumentException error) { throw new IOException("Invalid derivative request", error); }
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
            return input.equals(that.input) && defaultVariable.equals(that.defaultVariable) && positions.equals(that.positions);
        }
        @Override public int hashCode() { return Objects.hash(input, defaultVariable, positions); }
    }

    /**
     * One position: the position itself, the function's value and its slope (derivative) there.
     * Value and slope are Undefined where the function or its derivative has no finite real value
     * (a pole, outside the domain, a corner or a vertical tangent), Unsupported where the plugin
     * cannot decide (for example on the boundary between two pieces).
     */
    public static final class Point {
        public final MathResult position, value, slope;
        public Point(MathResult position, MathResult value, MathResult slope) {
            if (position == null || value == null || slope == null) throw new IllegalArgumentException("Invalid derivative point");
            for (MathResult result : Arrays.asList(position, value, slope))
                if (result.status == MathResult.Status.UNEVALUATED) throw new IllegalArgumentException("Invalid derivative point");
            if (value.status != MathResult.Status.EXACT && value.status != MathResult.Status.APPROXIMATE
                    && (slope.status == MathResult.Status.EXACT || slope.status == MathResult.Status.APPROXIMATE))
                throw new IllegalArgumentException("Slope without a value");
            this.position = position; this.value = value; this.slope = slope;
        }
    }

    public final long revision, computeNanos;
    public final String requestHash, engine, variable, derivative;
    public final int status, orientation;
    public final List<Point> points;

    /**
     * @param derivative the derivative as raw function-dialect text without a left-hand side ("2x"),
     *     or empty when it has no form in the dialect; empty unless {@code status} is READY.
     */
    public DerivativeEval(long revision, String requestHash, String engine, int status, String variable, int orientation,
            String derivative, long computeNanos, List<Point> points) {
        if (revision < 0 || requestHash == null || !requestHash.matches("[0-9a-f]{64}") || engine == null || engine.isEmpty()
                || engine.length() > 80 || status < READY || status > TIMEOUT || !("x".equals(variable) || "y".equals(variable))
                || (orientation != GraphResult.Y_OF_X && orientation != GraphResult.X_OF_Y) || derivative == null
                || derivative.length() > MathProtocol.MAX_INPUT_CHARS || computeNanos < 0 || points == null || points.size() > MAX_POSITIONS
                || (status != READY && (!derivative.isEmpty() || !points.isEmpty())))
            throw new IllegalArgumentException("Invalid derivative result");
        for (Point point : points)
            for (MathResult result : Arrays.asList(point.position, point.value, point.slope))
                if (!result.inputHash.equals(requestHash) || result.revision != revision || !result.engine.equals(engine))
                    throw new IllegalArgumentException("Mixed derivative result identity");
        this.revision = revision; this.requestHash = requestHash; this.engine = engine; this.status = status;
        this.variable = variable; this.orientation = orientation; this.derivative = derivative; this.computeNanos = computeNanos;
        this.points = Collections.unmodifiableList(new ArrayList<>(points));
    }

    /** Rejects a result that is not for this request and revision, or lacks a point per position. */
    public void requireMatches(Request request, long expectedRevision) {
        if (revision != expectedRevision || !requestHash.equals(request.hash())
                || (status == READY && points.size() != request.positions.size()))
            throw new IllegalArgumentException("Derivative result does not match its request");
    }

    public void write(OutputStream output) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(bytes);
        data.writeInt(FORMAT); data.writeLong(revision); data.writeUTF(requestHash); data.writeUTF(engine);
        data.writeInt(status); data.writeUTF(variable); data.writeInt(orientation); data.writeUTF(derivative);
        data.writeLong(computeNanos); data.writeInt(points.size());
        for (Point point : points) {
            for (MathResult result : Arrays.asList(point.position, point.value, point.slope)) {
                ByteArrayOutputStream item = new ByteArrayOutputStream(); result.write(item);
                data.writeInt(item.size()); item.writeTo(data);
            }
        }
        data.flush();
        if (bytes.size() > MAX_RESULT_BYTES) throw new IOException("Derivative result exceeds byte budget");
        bytes.writeTo(output);
        output.flush();
    }

    public static DerivativeEval read(InputStream input) throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        while (raw.size() <= MAX_RESULT_BYTES) {
            int count = input.read(buffer, 0, Math.min(buffer.length, MAX_RESULT_BYTES + 1 - raw.size()));
            if (count < 0) break;
            raw.write(buffer, 0, count);
        }
        if (raw.size() > MAX_RESULT_BYTES) throw new IOException("Derivative result exceeds byte budget");
        DataInputStream data = new DataInputStream(new ByteArrayInputStream(raw.toByteArray()));
        try {
            if (data.readInt() != FORMAT) throw new IOException("Unsupported derivative result format");
            long revision = data.readLong(); String hash = data.readUTF(), engine = data.readUTF();
            int status = data.readInt(); String variable = data.readUTF(); int orientation = data.readInt();
            String derivative = data.readUTF(); long nanos = data.readLong();
            int count = data.readInt();
            if (count < 0 || count > MAX_POSITIONS) throw new IOException("Invalid derivative point count");
            List<Point> points = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                MathResult[] results = new MathResult[3];
                for (int r = 0; r < 3; r++) {
                    int length = data.readInt();
                    if (length < 1 || length > MathResult.MAX_BYTES) throw new IOException("Invalid derivative output length");
                    byte[] bytes = new byte[length]; data.readFully(bytes);
                    results[r] = MathResult.read(new ByteArrayInputStream(bytes));
                }
                points.add(new Point(results[0], results[1], results[2]));
            }
            if (data.read() != -1) throw new IOException("Trailing derivative result data");
            return new DerivativeEval(revision, hash, engine, status, variable, orientation, derivative, nanos, points);
        } catch (IllegalArgumentException | NullPointerException error) { throw new IOException("Invalid derivative result", error); }
    }
}
