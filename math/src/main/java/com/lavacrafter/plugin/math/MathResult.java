// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import java.io.*;
import java.util.*;

public final class MathResult {
    public static final int FORMAT = 1;
    public static final int MAX_BYTES = 64 * 1024;
    public enum Status { EXACT, APPROXIMATE, UNDEFINED, UNSUPPORTED, UNEVALUATED, TIMEOUT }
    public final long revision;
    public final String inputHash, engine, domain, message;
    public final Status status;
    public final MathValue value;
    public final String approximation;
    public final int precisionBits;
    public final List<String> conditions;

    public MathResult(long revision, String inputHash, String engine, Status status, MathValue value,
            String approximation, int precisionBits, String domain, List<String> conditions, String message) {
        if (revision < 0 || !inputHash.matches("[0-9a-f]{64}") || engine.length() < 1 || engine.length() > 80
                || !domain.equals("real") || message.length() > 256 || conditions.size() > 8
                || conditions.stream().anyMatch(s -> s.length() > 128)
                || (approximation == null ? precisionBits != 0 : !MathValue.decimal(approximation) || precisionBits != 53))
            throw new IllegalArgumentException("Invalid result metadata");
        Objects.requireNonNull(status);
        boolean hasValue = status == Status.EXACT || status == Status.APPROXIMATE || status == Status.UNEVALUATED;
        if (hasValue != (value != null) || (status == Status.EXACT && value.hasDecimal())
                || (status == Status.APPROXIMATE && approximation == null) || (!hasValue && approximation != null))
            throw new IllegalArgumentException("Invalid result state");
        this.revision = revision; this.inputHash = inputHash; this.engine = engine; this.status = status;
        this.value = value; this.approximation = approximation; this.precisionBits = precisionBits; this.domain = domain;
        this.conditions = Collections.unmodifiableList(new ArrayList<>(conditions)); this.message = message;
    }
    public void write(OutputStream output) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(); DataOutputStream data = new DataOutputStream(bytes);
        data.writeInt(FORMAT); data.writeLong(revision); data.writeUTF(inputHash); data.writeUTF(engine); data.writeUTF(status.name());
        data.writeUTF(domain); data.writeUTF(message); data.writeInt(conditions.size());
        for (String condition : conditions) data.writeUTF(condition);
        data.writeBoolean(value != null); if (value != null) writeNode(data, value);
        data.writeBoolean(approximation != null); if (approximation != null) data.writeUTF(approximation);
        data.writeInt(precisionBits); data.flush();
        if (bytes.size() > MAX_BYTES) throw new IOException("Exact result exceeds budget");
        bytes.writeTo(output);
    }
    public static MathResult read(InputStream input) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(); byte[] buffer = new byte[4096];
        while (bytes.size() <= MAX_BYTES) {
            int count = input.read(buffer, 0, Math.min(buffer.length, MAX_BYTES + 1 - bytes.size()));
            if (count < 0) break; bytes.write(buffer, 0, count);
        }
        if (bytes.size() > MAX_BYTES) throw new IOException("Exact result exceeds budget");
        DataInputStream data = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        try {
            if (data.readInt() != FORMAT) throw new IOException("Unsupported exact format");
            long revision = data.readLong(); String hash = data.readUTF(), engine = data.readUTF(); Status status = Status.valueOf(data.readUTF());
            String domain = data.readUTF(), message = data.readUTF(); int n = data.readInt();
            if (n < 0 || n > 8) throw new IOException("Invalid conditions");
            List<String> conditions = new ArrayList<>(); for (int i = 0; i < n; i++) conditions.add(data.readUTF());
            MathValue value = data.readBoolean() ? readNode(data, 0, new int[] {0}) : null;
            String approximation = data.readBoolean() ? data.readUTF() : null;
            MathResult result = new MathResult(revision, hash, engine, status, value, approximation, data.readInt(), domain, conditions, message);
            if (data.read() != -1) throw new IOException("Trailing result bytes");
            return result;
        } catch (IllegalArgumentException | NullPointerException e) { throw new IOException("Malformed exact result", e); }
    }
    static void writeNode(DataOutputStream data, MathValue value) throws IOException {
        data.writeUTF(value.kind.name()); data.writeUTF(value.text); data.writeUTF(value.denominator);
        data.writeUTF(value.operator == null ? "" : value.operator.name()); data.writeInt(value.arguments.size());
        for (MathValue child : value.arguments) writeNode(data, child);
    }
    static MathValue readNode(DataInputStream data, int depth, int[] count) throws IOException {
        if (depth > 32 || ++count[0] > 256) throw new IOException("Value tree exceeds budget");
        MathValue.Kind kind = MathValue.Kind.valueOf(data.readUTF()); String text = data.readUTF(), denominator = data.readUTF(), op = data.readUTF();
        int n = data.readInt(); if (n < 0 || n > 64) throw new IOException("Invalid value arity");
        List<MathValue> children = new ArrayList<>(); for (int i = 0; i < n; i++) children.add(readNode(data, depth + 1, count));
        return new MathValue(kind, text, denominator, op.isEmpty() ? null : MathValue.Operator.valueOf(op), children);
    }
}
