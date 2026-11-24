// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import java.io.*;
import java.util.*;

/** Ordered scalar results. Completion and cancellation use the session's exact lane. */
public final class ScalarBatch {
    public static final int FORMAT = 1;
    public static final int MAX_BYTES = 1100000;
    public final List<MathResult> results;

    public ScalarBatch(List<MathResult> results) {
        if (results.isEmpty() || results.size() > MathProtocol.MAX_INPUTS)
            throw new IllegalArgumentException("Invalid scalar result count");
        MathResult first = Objects.requireNonNull(results.get(0));
        for (MathResult result : results) {
            if (result.revision != first.revision || !result.engine.equals(first.engine)
                    || result.status == MathResult.Status.UNEVALUATED)
                throw new IllegalArgumentException("Invalid scalar batch identity or state");
        }
        this.results = Collections.unmodifiableList(new ArrayList<>(results));
    }

    public void write(OutputStream output) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(bytes);
        data.writeInt(FORMAT); data.writeInt(results.size());
        for (MathResult result : results) {
            ByteArrayOutputStream item = new ByteArrayOutputStream(); result.write(item);
            data.writeInt(item.size()); item.writeTo(data);
        }
        data.flush();
        if (bytes.size() > MAX_BYTES) throw new IOException("Scalar results exceed byte budget");
        bytes.writeTo(output);
    }

    public static ScalarBatch read(InputStream input) throws IOException {
        DataInputStream data = new DataInputStream(input);
        if (data.readInt() != FORMAT) throw new IOException("Unsupported scalar batch format");
        int count = data.readInt();
        if (count < 1 || count > MathProtocol.MAX_INPUTS) throw new IOException("Invalid scalar result count");
        int total = 8;
        List<MathResult> results = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int length = data.readInt(); total += 4;
            if (length < 1 || length > MathResult.MAX_BYTES || total + length > MAX_BYTES)
                throw new IOException("Scalar results exceed byte budget");
            byte[] bytes = new byte[length]; data.readFully(bytes); total += length;
            results.add(MathResult.read(new ByteArrayInputStream(bytes)));
        }
        if (data.read() != -1) throw new IOException("Trailing scalar batch bytes");
        try { return new ScalarBatch(results); }
        catch (IllegalArgumentException | NullPointerException error) { throw new IOException("Malformed scalar batch", error); }
    }
}
