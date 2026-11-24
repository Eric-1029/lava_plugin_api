// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import org.junit.Test;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;

public class DerivativeEvalTest {
    private static final DerivativeEval.Request REQUEST = new DerivativeEval.Request("y=x^2", "x",
        Arrays.asList(GeometryEval.Operand.raw("1/3"), GeometryEval.Operand.approximate(0.5)));

    private static MathResult exact(String hash, MathValue value, String approximation) {
        return new MathResult(5, hash, "test", MathResult.Status.EXACT, value, approximation, 53, "real", Collections.emptyList(), "");
    }
    private static MathResult undefined(String hash) {
        return new MathResult(5, hash, "test", MathResult.Status.UNDEFINED, null, null, 0, "real", Collections.emptyList(), "");
    }

    @Test public void requestsEncodeCanonicallyAndHashTheirContent() throws Exception {
        DerivativeEval.Request decoded = DerivativeEval.Request.decode(REQUEST.encode());
        assertEquals(REQUEST, decoded);
        assertEquals(REQUEST.hash(), decoded.hash());
        assertNotEquals(REQUEST.hash(), new DerivativeEval.Request("y=x^2", "y", REQUEST.positions).hash());
        assertEquals(0, new DerivativeEval.Request("y=x^2", "x", Collections.emptyList()).positions.size());
        byte[] trailing = Arrays.copyOf(REQUEST.encode(), REQUEST.encode().length + 1);
        assertThrows(IOException.class, () -> DerivativeEval.Request.decode(trailing));
        List<GeometryEval.Operand> many = new ArrayList<>();
        for (int i = 0; i <= DerivativeEval.MAX_POSITIONS; i++) many.add(GeometryEval.Operand.approximate(i));
        assertThrows(IllegalArgumentException.class, () -> new DerivativeEval.Request("y=x", "x", many));
        assertThrows(IllegalArgumentException.class, () -> new DerivativeEval.Request("", "x", Collections.emptyList()));
        assertThrows(IllegalArgumentException.class, () -> new DerivativeEval.Request("y=x", "t", Collections.emptyList()));
    }

    @Test public void exactSlopesRoundTripAndBindTheRequest() throws Exception {
        String hash = REQUEST.hash();
        DerivativeEval.Point third = new DerivativeEval.Point(exact(hash, MathValue.rational("1", "3"), "0.3333333333333333"),
            exact(hash, MathValue.rational("1", "9"), "0.1111111111111111"), exact(hash, MathValue.rational("2", "3"), "0.6666666666666666"));
        DerivativeEval.Point half = new DerivativeEval.Point(exact(hash, MathValue.rational("1", "2"), "0.5"),
            exact(hash, MathValue.rational("1", "4"), "0.25"), exact(hash, MathValue.integer("1"), "1.0"));
        DerivativeEval written = new DerivativeEval(5, hash, "test", DerivativeEval.READY, "x", GraphResult.Y_OF_X, "2x", 7,
            Arrays.asList(third, half));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        written.write(output);
        DerivativeEval read = DerivativeEval.read(new ByteArrayInputStream(output.toByteArray()));
        read.requireMatches(REQUEST, 5);
        assertEquals("2x", read.derivative);
        assertEquals(MathValue.rational("2", "3"), read.points.get(0).slope.value);
        assertThrows(IllegalArgumentException.class, () -> read.requireMatches(REQUEST, 6));
        assertThrows(IllegalArgumentException.class, () -> read.requireMatches(new DerivativeEval.Request("y=x^2", "x",
            Collections.singletonList(GeometryEval.Operand.raw("1/3"))), 5));
        output.write(0);
        assertThrows(IOException.class, () -> DerivativeEval.read(new ByteArrayInputStream(output.toByteArray())));
    }

    @Test public void inconsistentResultsAreRejected() {
        String hash = REQUEST.hash();
        // A slope where the function itself has no value.
        assertThrows(IllegalArgumentException.class, () -> new DerivativeEval.Point(exact(hash, MathValue.integer("0"), "0.0"),
            undefined(hash), exact(hash, MathValue.integer("1"), "1.0")));
        // Points of another request, failures with content, derivative text over budget.
        DerivativeEval.Point other = new DerivativeEval.Point(exact("0".repeat(64), MathValue.integer("0"), "0.0"),
            undefined("0".repeat(64)), undefined("0".repeat(64)));
        assertThrows(IllegalArgumentException.class, () -> new DerivativeEval(5, hash, "test", DerivativeEval.READY, "x",
            GraphResult.Y_OF_X, "", 1, Collections.singletonList(other)));
        assertThrows(IllegalArgumentException.class, () -> new DerivativeEval(5, hash, "test", DerivativeEval.UNSUPPORTED, "x",
            GraphResult.Y_OF_X, "2x", 1, Collections.emptyList()));
        assertThrows(IllegalArgumentException.class, () -> new DerivativeEval(5, hash, "test", DerivativeEval.READY, "x",
            GraphResult.Y_OF_X, "x".repeat(MathProtocol.MAX_INPUT_CHARS + 1), 1, Collections.emptyList()));
        DerivativeEval timeout = new DerivativeEval(5, hash, "test", DerivativeEval.TIMEOUT, "x", GraphResult.Y_OF_X, "", 1, Collections.emptyList());
        timeout.requireMatches(REQUEST, 5);
    }
}
