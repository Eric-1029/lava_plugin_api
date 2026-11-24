// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/**
 * Negotiated (math2/5) exact geometry: constructions and measurements of points, lines and circles
 * computed from mathematical operands. Operands are a raw user input, an exact value returned by an
 * earlier result (so constructions can chain), or an approximate double that is never guessed into
 * an exact number. Outputs are {@link MathResult}s; this is never a document format and carries no
 * object, widget or layout identity.
 */
public final class GeometryEval {
    public static final int FORMAT = 1;
    public static final int MAX_ITEMS = 16;
    public static final int MAX_OPERANDS = 8;
    public static final int MAX_REQUEST_BYTES = 128 * 1024;
    public static final int MAX_RESULT_BYTES = 1_100_000;

    public static final int READY = 0, UNSUPPORTED = 1, TIMEOUT = 2;

    /** Construction and measurement kinds: operand count, output arity, maximum candidates. */
    public enum Kind {
        MIDPOINT(1, 4, 2, 1),             // x1 y1 x2 y2 -> x y
        DIVISION(2, 6, 2, 1),             // x1 y1 x2 y2 k n -> point k/n of the way
        LINE_LINE(3, 8, 2, 1),            // two lines through point pairs -> crossing (none if parallel)
        CIRCLE_3P(4, 6, 3, 1),            // three points -> cx cy r (none if collinear)
        LINE_CIRCLE(5, 7, 2, 2),          // ax ay bx by cx cy r -> crossings of the infinite line
        CIRCLE_CIRCLE(6, 6, 2, 2),        // c1x c1y r1 c2x c2y r2 -> crossings
        ROTATE(7, 5, 2, 1),               // x y px py degrees -> rotated point
        MIRROR_LINE(8, 6, 2, 1),          // x y ax ay bx by -> reflection across the line
        PROJECT(9, 6, 2, 1),              // x y ax ay bx by -> foot of the perpendicular
        PARALLEL(10, 7, 4, 1),            // ax ay bx by px py length -> line endpoints
        PERPENDICULAR(11, 7, 4, 1),       // ax ay bx by px py length -> line endpoints
        PERPENDICULAR_BISECTOR(12, 5, 4, 1), // ax ay bx by length -> line endpoints
        EXTEND(13, 5, 4, 1),              // ax ay bx by length -> line endpoints centred on the segment
        TANGENT(14, 6, 4, 1),             // cx cy r px py length -> tangent at the circle point towards p
        ANGLE_BISECTOR(15, 7, 4, 1),      // ax ay vx vy bx by length -> bisector line endpoints
        LENGTH(16, 4, 1, 1),              // x1 y1 x2 y2 -> distance
        ANGLE(17, 4, 1, 1),               // x1 y1 x2 y2 -> direction in degrees, atan2 convention
        CIRCLE_MEASURES(18, 1, 3, 1);     // r -> diameter circumference area

        public final int wire, operands, arity, maxCandidates;
        Kind(int wire, int operands, int arity, int maxCandidates) {
            this.wire = wire; this.operands = operands; this.arity = arity; this.maxCandidates = maxCandidates;
        }
        public static Kind fromWire(int wire) {
            for (Kind kind : values()) if (kind.wire == wire) return kind;
            throw new IllegalArgumentException("Unknown geometry kind");
        }
    }

    public static final class Operand {
        public static final int RAW = 1, VALUE = 2, APPROXIMATE = 3;
        public final int tag;
        public final String raw;
        public final MathValue value;
        public final double approximate;

        private Operand(int tag, String raw, MathValue value, double approximate) {
            this.tag = tag; this.raw = raw; this.value = value; this.approximate = approximate;
        }
        /** A raw user input, interpreted with the scalar input dialect of evaluateInputs. */
        public static Operand raw(String input) {
            if (input == null || input.isEmpty() || input.length() > MathProtocol.MAX_INPUT_CHARS) throw new IllegalArgumentException("Invalid raw operand");
            return new Operand(RAW, input, null, Double.NaN);
        }
        /** An exact value previously returned by the plugin; decimal nodes are rejected. */
        public static Operand value(MathValue value) {
            if (value == null || value.hasDecimal() || containsVariable(value)) throw new IllegalArgumentException("Invalid exact operand");
            return new Operand(VALUE, null, value, Double.NaN);
        }
        /** A host double; results depending on it are approximate. */
        public static Operand approximate(double value) {
            if (!Double.isFinite(value) || Math.abs(value) > 1e12) throw new IllegalArgumentException("Invalid approximate operand");
            return new Operand(APPROXIMATE, null, null, value);
        }
        void write(DataOutputStream data) throws IOException {
            data.writeInt(tag);
            if (tag == RAW) data.writeUTF(raw);
            else if (tag == VALUE) MathResult.writeNode(data, value);
            else data.writeDouble(approximate);
        }
        static Operand read(DataInputStream data) throws IOException {
            int tag = data.readInt();
            try {
                if (tag == RAW) return raw(data.readUTF());
                if (tag == VALUE) return value(MathResult.readNode(data, 0, new int[] {0}));
                if (tag == APPROXIMATE) return approximate(data.readDouble());
            } catch (IllegalArgumentException error) { throw new IOException("Invalid operand", error); }
            throw new IOException("Unknown operand tag");
        }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Operand)) return false;
            Operand that = (Operand) other;
            return tag == that.tag && Objects.equals(raw, that.raw) && Objects.equals(value, that.value)
                    && Double.compare(approximate, that.approximate) == 0;
        }
        @Override public int hashCode() { return Objects.hash(tag, raw, value, approximate); }
        private static boolean containsVariable(MathValue value) {
            if (value.kind == MathValue.Kind.SYMBOL && "x".equals(value.text)) return true;
            for (MathValue child : value.arguments) if (containsVariable(child)) return true;
            return false;
        }
    }

    public static final class Item {
        public final Kind kind;
        public final List<Operand> operands;
        public Item(Kind kind, List<Operand> operands) {
            if (kind == null || operands == null || operands.size() != kind.operands) throw new IllegalArgumentException("Invalid geometry item");
            for (Operand operand : operands) Objects.requireNonNull(operand);
            this.kind = kind; this.operands = Collections.unmodifiableList(new ArrayList<>(operands));
        }
        void write(DataOutputStream data) throws IOException {
            data.writeInt(kind.wire); data.writeInt(operands.size());
            for (Operand operand : operands) operand.write(data);
        }
        static Item read(DataInputStream data) throws IOException {
            int wire = data.readInt(); int count = data.readInt();
            if (count < 0 || count > MAX_OPERANDS) throw new IOException("Invalid operand count");
            List<Operand> operands = new ArrayList<>(count);
            for (int i = 0; i < count; i++) operands.add(Operand.read(data));
            try { return new Item(Kind.fromWire(wire), operands); }
            catch (IllegalArgumentException error) { throw new IOException("Invalid geometry item", error); }
        }
        /** SHA-256 of the canonical encoding; every output MathResult of this item carries it. */
        public String hash() {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream data = new DataOutputStream(bytes);
                write(data); data.flush();
                byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray());
                StringBuilder value = new StringBuilder(64);
                for (byte b : digest) value.append(String.format(Locale.ROOT, "%02x", b & 255));
                return value.toString();
            } catch (IOException | NoSuchAlgorithmException error) { throw new AssertionError(error); }
        }
        @Override public boolean equals(Object other) {
            return other instanceof Item && kind == ((Item) other).kind && operands.equals(((Item) other).operands);
        }
        @Override public int hashCode() { return kind.hashCode() * 31 + operands.hashCode(); }
    }

    public static final class Request {
        public final List<Item> items;
        public Request(List<Item> items) {
            if (items == null || items.isEmpty() || items.size() > MAX_ITEMS) throw new IllegalArgumentException("Invalid item count");
            int chars = 0;
            for (Item item : items) for (Operand operand : item.operands) if (operand.raw != null) chars += operand.raw.length();
            if (chars > MathProtocol.MAX_TOTAL_INPUT_CHARS) throw new IllegalArgumentException("Geometry request exceeds input budget");
            this.items = Collections.unmodifiableList(new ArrayList<>(items));
            encode();
        }
        public byte[] encode() {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream data = new DataOutputStream(bytes);
                data.writeInt(FORMAT); data.writeInt(items.size());
                for (Item item : items) item.write(data);
                data.flush();
                if (bytes.size() > MAX_REQUEST_BYTES) throw new IllegalArgumentException("Geometry request exceeds byte budget");
                return bytes.toByteArray();
            } catch (IOException error) { throw new AssertionError(error); }
        }
        public static Request decode(byte[] encoded) throws IOException {
            if (encoded == null || encoded.length > MAX_REQUEST_BYTES) throw new IOException("Geometry request exceeds byte budget");
            DataInputStream data = new DataInputStream(new ByteArrayInputStream(encoded));
            if (data.readInt() != FORMAT) throw new IOException("Unsupported geometry request format");
            int count = data.readInt();
            if (count < 1 || count > MAX_ITEMS) throw new IOException("Invalid item count");
            List<Item> items = new ArrayList<>(count);
            for (int i = 0; i < count; i++) items.add(Item.read(data));
            if (data.read() != -1) throw new IOException("Trailing geometry request data");
            try { return new Request(items); }
            catch (IllegalArgumentException error) { throw new IOException("Invalid geometry request", error); }
        }
    }

    /** All candidates of one item; each candidate holds {@code kind.arity} results in output order. */
    public static final class Solution {
        public final String itemHash;
        public final int status;
        public final List<List<MathResult>> candidates;
        public Solution(String itemHash, int status, List<List<MathResult>> candidates) {
            if (itemHash == null || !itemHash.matches("[0-9a-f]{64}") || status < READY || status > TIMEOUT || candidates == null
                    || (status != READY && !candidates.isEmpty()))
                throw new IllegalArgumentException("Invalid geometry solution");
            List<List<MathResult>> copy = new ArrayList<>();
            for (List<MathResult> candidate : candidates) {
                for (MathResult result : candidate) {
                    if (!result.inputHash.equals(itemHash) || result.status == MathResult.Status.UNEVALUATED)
                        throw new IllegalArgumentException("Invalid geometry output");
                }
                copy.add(Collections.unmodifiableList(new ArrayList<>(candidate)));
            }
            this.itemHash = itemHash; this.status = status; this.candidates = Collections.unmodifiableList(copy);
        }
    }

    public static final class Result {
        public final long revision;
        public final String engine;
        public final List<Solution> solutions;
        public Result(long revision, String engine, List<Solution> solutions) {
            if (revision < 0 || engine == null || engine.isEmpty() || engine.length() > 80 || solutions == null
                    || solutions.isEmpty() || solutions.size() > MAX_ITEMS)
                throw new IllegalArgumentException("Invalid geometry result");
            for (Solution solution : solutions)
                for (List<MathResult> candidate : solution.candidates)
                    for (MathResult result : candidate)
                        if (result.revision != revision || !result.engine.equals(engine)) throw new IllegalArgumentException("Mixed geometry result identity");
            this.revision = revision; this.engine = engine;
            this.solutions = Collections.unmodifiableList(new ArrayList<>(solutions));
        }

        /** Rejects results whose order, candidate counts or arities do not match the request. */
        public void requireMatches(Request request, long expectedRevision) {
            if (revision != expectedRevision || solutions.size() != request.items.size())
                throw new IllegalArgumentException("Geometry result does not match its request");
            for (int i = 0; i < solutions.size(); i++) {
                Item item = request.items.get(i);
                Solution solution = solutions.get(i);
                if (!solution.itemHash.equals(item.hash()) || solution.candidates.size() > item.kind.maxCandidates)
                    throw new IllegalArgumentException("Geometry result order mismatch");
                for (List<MathResult> candidate : solution.candidates)
                    if (candidate.size() != item.kind.arity) throw new IllegalArgumentException("Geometry output arity mismatch");
            }
        }

        public void write(OutputStream output) throws IOException {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream data = new DataOutputStream(bytes);
            data.writeInt(FORMAT); data.writeLong(revision); data.writeUTF(engine); data.writeInt(solutions.size());
            for (Solution solution : solutions) {
                data.writeUTF(solution.itemHash); data.writeInt(solution.status); data.writeInt(solution.candidates.size());
                for (List<MathResult> candidate : solution.candidates) {
                    data.writeInt(candidate.size());
                    for (MathResult result : candidate) {
                        ByteArrayOutputStream item = new ByteArrayOutputStream(); result.write(item);
                        data.writeInt(item.size()); item.writeTo(data);
                    }
                }
            }
            data.flush();
            if (bytes.size() > MAX_RESULT_BYTES) throw new IOException("Geometry result exceeds byte budget");
            bytes.writeTo(output);
            output.flush();
        }

        public static Result read(InputStream input) throws IOException {
            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            while (raw.size() <= MAX_RESULT_BYTES) {
                int count = input.read(buffer, 0, Math.min(buffer.length, MAX_RESULT_BYTES + 1 - raw.size()));
                if (count < 0) break;
                raw.write(buffer, 0, count);
            }
            if (raw.size() > MAX_RESULT_BYTES) throw new IOException("Geometry result exceeds byte budget");
            DataInputStream data = new DataInputStream(new ByteArrayInputStream(raw.toByteArray()));
            if (data.readInt() != FORMAT) throw new IOException("Unsupported geometry result format");
            long revision = data.readLong(); String engine = data.readUTF(); int count = data.readInt();
            if (count < 1 || count > MAX_ITEMS) throw new IOException("Invalid solution count");
            List<Solution> solutions = new ArrayList<>(count);
            try {
                for (int i = 0; i < count; i++) {
                    String hash = data.readUTF(); int status = data.readInt(); int candidates = data.readInt();
                    if (candidates < 0 || candidates > 2) throw new IOException("Invalid candidate count");
                    List<List<MathResult>> list = new ArrayList<>(candidates);
                    for (int c = 0; c < candidates; c++) {
                        int arity = data.readInt();
                        if (arity < 1 || arity > 4) throw new IOException("Invalid output arity");
                        List<MathResult> outputs = new ArrayList<>(arity);
                        for (int o = 0; o < arity; o++) {
                            int length = data.readInt();
                            if (length < 1 || length > MathResult.MAX_BYTES) throw new IOException("Invalid output length");
                            byte[] bytes = new byte[length]; data.readFully(bytes);
                            outputs.add(MathResult.read(new ByteArrayInputStream(bytes)));
                        }
                        list.add(outputs);
                    }
                    solutions.add(new Solution(hash, status, list));
                }
                if (data.read() != -1) throw new IOException("Trailing geometry result data");
                return new Result(revision, engine, solutions);
            } catch (IllegalArgumentException error) { throw new IOException("Invalid geometry result", error); }
        }
    }

    private GeometryEval() {}
}
