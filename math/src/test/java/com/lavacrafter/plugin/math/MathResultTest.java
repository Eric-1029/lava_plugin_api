// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import java.io.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class MathResultTest {
    private MathResult result(MathValue value) {
        return new MathResult(7, CurveBatch.hashExpression("input"), "test-engine", MathResult.Status.EXACT, value,
            "0.5", 53, "real", Collections.emptyList(), "");
    }
    @Test public void exactStructureAndLargeIntegersSurviveWireRoundtrip() throws Exception {
        for (MathValue value : Arrays.asList(MathValue.integer("9007199254740994"), MathValue.rational("1", "2"),
                MathValue.symbol("Pi"), MathValue.apply(MathValue.Operator.SQRT, Arrays.asList(MathValue.integer("2"))))) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(); result(value).write(bytes);
            MathResult restored = MathResult.read(new ByteArrayInputStream(bytes.toByteArray()));
            assertEquals(value, restored.value); assertEquals(7, restored.revision); assertEquals(MathResult.Status.EXACT, restored.status);
        }
    }
    @Test public void malformedTypesStatesTreesAndBudgetsAreRejected() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> MathValue.integer("01"));
        assertThrows(IllegalArgumentException.class, () -> MathValue.rational("1", "0"));
        assertThrows(IllegalArgumentException.class, () -> result(MathValue.decimalValue("0.5")));
        MathValue value = MathValue.integer("1");
        for (int i = 0; i < 32; i++) value = MathValue.apply(MathValue.Operator.SQRT, Arrays.asList(value));
        final MathValue tooDeep = value;
        assertThrows(IllegalArgumentException.class, () -> MathValue.apply(MathValue.Operator.SQRT, Arrays.asList(tooDeep)));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(); result(MathValue.rational("1", "2")).write(bytes);
        byte[] trailing = Arrays.copyOf(bytes.toByteArray(), bytes.size() + 1);
        assertThrows(IOException.class, () -> MathResult.read(new ByteArrayInputStream(trailing)));
        assertThrows(IOException.class, () -> MathResult.read(new ByteArrayInputStream(new byte[MathResult.MAX_BYTES + 1])));
    }
}
