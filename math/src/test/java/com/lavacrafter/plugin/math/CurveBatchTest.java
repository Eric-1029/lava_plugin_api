// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import org.junit.Test;
import java.io.*;
import static org.junit.Assert.*;

public class CurveBatchTest {
    private static byte[] batch(double... xs) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(bytes);
        data.writeInt(CurveBatch.FORMAT); data.writeLong(1); data.writeUTF(CurveBatch.hashExpression("x")); data.writeUTF("test");
        data.writeDouble(-1); data.writeDouble(1); data.writeDouble(-1); data.writeDouble(1);
        data.writeLong(0); data.writeInt(xs.length);
        for (int i = 0; i < xs.length; i++) { data.writeDouble(xs[i]); data.writeDouble(0); data.writeBoolean(i > 0); }
        data.flush();
        return bytes.toByteArray();
    }

    /** A well-framed batch with invalid content is a decode failure: an IOException, as for every reader. */
    @Test public void invalidContentIsAnIOException() throws Exception {
        assertEquals(2, CurveBatch.read(new ByteArrayInputStream(batch(-1, 1))).points.size());
        IOException outside = assertThrows(IOException.class, () -> CurveBatch.read(new ByteArrayInputStream(batch(-1, 5))));
        assertTrue(outside.getCause() instanceof IllegalArgumentException);
        assertThrows(IOException.class, () -> CurveBatch.read(new ByteArrayInputStream(batch(1, -1))));
    }
}
