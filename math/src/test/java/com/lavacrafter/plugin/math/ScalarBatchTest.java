// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.util.*;

public class ScalarBatchTest {
    private MathResult result(long revision, String engine) {
        return new MathResult(revision, CurveBatch.hashExpression("1/2"), engine, MathResult.Status.EXACT,
            MathValue.rational("1", "2"), "0.5", 53, "real", List.of(), "");
    }
    private byte[] encode(ScalarBatch batch) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(); batch.write(bytes); return bytes.toByteArray();
    }
    @Test public void orderedResultsRoundTripWithoutOwningCallerList() throws Exception {
        List<MathResult> original = new ArrayList<>(List.of(result(7, "core"), result(7, "core")));
        ScalarBatch batch = new ScalarBatch(original); original.clear();
        ScalarBatch decoded = ScalarBatch.read(new ByteArrayInputStream(encode(batch)));
        assertEquals(2, decoded.results.size()); assertEquals("1", decoded.results.get(0).value.text);
        assertThrows(UnsupportedOperationException.class, () -> batch.results.clear());
    }
    @Test public void mixedRevisionOrEngineCannotFormOneBatch() {
        assertThrows(IllegalArgumentException.class, () -> new ScalarBatch(List.of(result(1,"core"), result(2,"core"))));
        assertThrows(IllegalArgumentException.class, () -> new ScalarBatch(List.of(result(1,"core"), result(1,"other"))));
    }
    @Test public void inputCountPerFieldAndTotalBudgetsAreIndependentOfLegacy128Limit() {
        MathProtocol.validateInputs(new String[]{"1".repeat(200)});
        assertThrows(IllegalArgumentException.class, () -> MathProtocol.validateInputs(new String[0]));
        assertThrows(IllegalArgumentException.class, () -> MathProtocol.validateInputs(new String[17]));
        assertThrows(IllegalArgumentException.class, () -> MathProtocol.validateInputs(new String[]{null}));
        assertThrows(IllegalArgumentException.class, () -> MathProtocol.validateInputs(new String[]{"1".repeat(2049)}));
        assertThrows(IllegalArgumentException.class, () -> MathProtocol.validateInputs(Collections.nCopies(5, "1".repeat(2048)).toArray(new String[0])));
    }
    @Test public void unknownFormatTrailingTruncatedAndOversizedLengthsAreRejected() throws Exception {
        byte[] valid = encode(new ScalarBatch(List.of(result(7,"core"))));
        byte[] unknown = valid.clone(); unknown[3] = 2;
        assertThrows(IOException.class, () -> ScalarBatch.read(new ByteArrayInputStream(unknown)));
        assertThrows(IOException.class, () -> ScalarBatch.read(new ByteArrayInputStream(Arrays.copyOf(valid, valid.length+1))));
        assertThrows(IOException.class, () -> ScalarBatch.read(new ByteArrayInputStream(Arrays.copyOf(valid, valid.length-1))));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(); DataOutputStream data = new DataOutputStream(bytes);
        data.writeInt(1); data.writeInt(1); data.writeInt(Integer.MAX_VALUE);
        assertThrows(IOException.class, () -> ScalarBatch.read(new ByteArrayInputStream(bytes.toByteArray())));
    }
}
