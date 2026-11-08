package com.lavacrafter.plugin.math;

import com.lavacrafter.plugin.math.MathProtocol;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONException;
import org.json.JSONObject;

public final class MathEditorDraft {
    public final String expression;
    public final double pointX;
    public final double pointY;

    public MathEditorDraft(String expression, double pointX, double pointY) {
        if (expression == null || expression.length() > 128
                || !Double.isFinite(pointX) || !Double.isFinite(pointY)
                || Math.abs(pointX) > 1_000_000 || Math.abs(pointY) > 1_000_000) {
            throw new IllegalArgumentException("Invalid editor draft");
        }
        this.expression = expression;
        this.pointX = pointX;
        this.pointY = pointY;
    }

    public byte[] encode() throws JSONException {
        return new JSONObject().put("schema", "math-editor/1").put("expression", expression)
                .put("pointX", pointX).put("pointY", pointY).toString().getBytes(StandardCharsets.UTF_8);
    }

    public static MathEditorDraft decode(byte[] bytes) throws JSONException {
        if (bytes.length > MathProtocol.MAX_EDITOR_BYTES) throw new IllegalArgumentException("Document too large");
        JSONObject json = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        if (!"math-editor/1".equals(json.getString("schema"))) throw new IllegalArgumentException("Unsupported editor schema");
        return new MathEditorDraft(json.getString("expression"), json.getDouble("pointX"), json.getDouble("pointY"));
    }

    public static byte[] readBytes(InputStream stream) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        while (output.size() <= MathProtocol.MAX_EDITOR_BYTES) {
            int count = stream.read(buffer, 0, Math.min(buffer.length,
                    MathProtocol.MAX_EDITOR_BYTES + 1 - output.size()));
            if (count < 0) return output.toByteArray();
            output.write(buffer, 0, count);
        }
        throw new IOException("Document too large");
    }
}
