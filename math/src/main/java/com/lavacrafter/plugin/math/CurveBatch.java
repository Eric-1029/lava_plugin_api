// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import com.lavacrafter.plugin.math.MathProtocol;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

public final class CurveBatch {
    public static final int FORMAT = 2;
    public static final int MAX_BYTES = 64 * 1024;
    public final long revision;
    public final String inputHash;
    public final String engine;
    public final double minX, maxX, minY, maxY;
    public final long computeNanos;
    public final List<Point> points;

    public static final class Point {
        public final double x, y;
        public final boolean connected;
        public Point(double x, double y, boolean connected) {
            this.x = x; this.y = y; this.connected = connected;
        }
    }

    public CurveBatch(long revision, String inputHash, String engine,
            double minX, double maxX, double minY, double maxY, long computeNanos, List<Point> points) {
        validateViewport(minX, maxX, minY, maxY);
        if (revision < 0 || computeNanos < 0 || !inputHash.matches("[0-9a-f]{64}")
                || engine.isEmpty() || engine.length() > 80
                || points.size() < 2 || points.size() > MathProtocol.MAX_SAMPLES) {
            throw new IllegalArgumentException("Invalid curve header");
        }
        Point previous = null;
        for (Point point : points) {
            if (!Double.isFinite(point.x) || Double.isInfinite(point.y)
                    || point.x < minX || point.x > maxX
                    || (previous != null && point.x <= previous.x)
                    || (point.connected && (previous == null || !Double.isFinite(previous.y) || !Double.isFinite(point.y)))) {
                throw new IllegalArgumentException("Invalid curve points");
            }
            previous = point;
        }
        this.revision = revision; this.inputHash = inputHash; this.engine = engine;
        this.minX = minX; this.maxX = maxX; this.minY = minY; this.maxY = maxY;
        this.computeNanos = computeNanos;
        this.points = Collections.unmodifiableList(new ArrayList<>(points));
    }

    public static void validateViewport(double minX, double maxX, double minY, double maxY) {
        if (!Double.isFinite(minX) || !Double.isFinite(maxX) || !Double.isFinite(minY) || !Double.isFinite(maxY)
                || minX >= maxX || minY >= maxY || maxX - minX > 1e6 || maxY - minY > 1e6
                || Math.abs(minX) > 1e6 || Math.abs(maxX) > 1e6 || Math.abs(minY) > 1e6 || Math.abs(maxY) > 1e6) {
            throw new IllegalArgumentException("Invalid curve viewport");
        }
    }

    public void write(OutputStream output) throws IOException {
        DataOutputStream data = new DataOutputStream(output);
        data.writeInt(FORMAT); data.writeLong(revision); data.writeUTF(inputHash); data.writeUTF(engine);
        data.writeDouble(minX); data.writeDouble(maxX); data.writeDouble(minY); data.writeDouble(maxY);
        data.writeLong(computeNanos); data.writeInt(points.size());
        for (Point point : points) {
            data.writeDouble(point.x); data.writeDouble(point.y); data.writeBoolean(point.connected);
        }
        data.flush();
    }

    public static CurveBatch read(InputStream input) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        while (bytes.size() <= MAX_BYTES) {
            int count = input.read(buffer, 0, Math.min(buffer.length, MAX_BYTES + 1 - bytes.size()));
            if (count < 0) break;
            bytes.write(buffer, 0, count);
        }
        if (bytes.size() > MAX_BYTES) throw new IOException("Curve exceeds byte budget");
        DataInputStream data = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        if (data.readInt() != FORMAT) throw new IOException("Unsupported curve format");
        long revision = data.readLong(); String hash = data.readUTF(); String engine = data.readUTF();
        double minX = data.readDouble(), maxX = data.readDouble(), minY = data.readDouble(), maxY = data.readDouble();
        long nanos = data.readLong(); int count = data.readInt();
        if (count < 2 || count > MathProtocol.MAX_SAMPLES) throw new IOException("Curve exceeds point budget");
        List<Point> points = new ArrayList<>(count);
        for (int i = 0; i < count; i++) points.add(new Point(data.readDouble(), data.readDouble(), data.readBoolean()));
        if (data.read() != -1) throw new IOException("Trailing curve data");
        // Well framed but invalid content is a decode failure like any other (an IOException).
        try {
            return new CurveBatch(revision, hash, engine, minX, maxX, minY, maxY, nanos, points);
        } catch (IllegalArgumentException | NullPointerException error) { throw new IOException("Invalid curve batch", error); }
    }

    public static String hashExpression(String expression) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(expression.getBytes(StandardCharsets.UTF_8));
            StringBuilder value = new StringBuilder(64);
            for (byte b : digest) value.append(String.format(Locale.ROOT, "%02x", b & 255));
            return value.toString();
        } catch (NoSuchAlgorithmException error) { throw new AssertionError(error); }
    }
}
