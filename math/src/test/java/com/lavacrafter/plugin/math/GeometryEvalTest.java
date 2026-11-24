// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import org.junit.Test;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;

public class GeometryEvalTest {
    private static GeometryEval.Operand raw(String text) { return GeometryEval.Operand.raw(text); }
    private static MathResult exact(String hash, MathValue value) {
        return new MathResult(3, hash, "engine", MathResult.Status.EXACT, value, "0.5", 53, "real", Collections.emptyList(), "");
    }

    @Test public void requestRoundTripsRawExactAndApproximateOperands() throws Exception {
        MathValue half = MathValue.rational("1", "2");
        MathValue root = MathValue.apply(MathValue.Operator.SQRT, Collections.singletonList(MathValue.integer("2")));
        GeometryEval.Item midpoint = new GeometryEval.Item(GeometryEval.Kind.MIDPOINT, Arrays.asList(
            raw("1/3"), GeometryEval.Operand.value(half), GeometryEval.Operand.value(root), GeometryEval.Operand.approximate(0.1)));
        GeometryEval.Item measures = new GeometryEval.Item(GeometryEval.Kind.CIRCLE_MEASURES, Collections.singletonList(raw("\\sqrt{8}")));
        GeometryEval.Request request = new GeometryEval.Request(Arrays.asList(midpoint, measures));
        GeometryEval.Request read = GeometryEval.Request.decode(request.encode());
        assertEquals(request.items, read.items);
        assertEquals(midpoint.hash(), read.items.get(0).hash());
        assertNotEquals(midpoint.hash(), measures.hash());
        byte[] trailing = Arrays.copyOf(request.encode(), request.encode().length + 1);
        assertThrows(IOException.class, () -> GeometryEval.Request.decode(trailing));
    }

    @Test public void operandsAndItemsAreBounded() {
        assertThrows(IllegalArgumentException.class, () -> GeometryEval.Operand.value(MathValue.decimalValue("0.5")));
        assertThrows(IllegalArgumentException.class, () -> GeometryEval.Operand.value(MathValue.symbol("x")));
        assertThrows(IllegalArgumentException.class, () -> GeometryEval.Operand.approximate(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> raw(""));
        assertThrows(IllegalArgumentException.class, () -> new GeometryEval.Item(GeometryEval.Kind.MIDPOINT, Collections.singletonList(raw("1"))));
        assertThrows(IllegalArgumentException.class, () -> new GeometryEval.Request(Collections.nCopies(GeometryEval.MAX_ITEMS + 1,
            new GeometryEval.Item(GeometryEval.Kind.CIRCLE_MEASURES, Collections.singletonList(raw("1"))))));
        char[] big = new char[MathProtocol.MAX_INPUT_CHARS];
        Arrays.fill(big, '1');
        assertThrows(IllegalArgumentException.class, () -> new GeometryEval.Request(Collections.nCopies(5,
            new GeometryEval.Item(GeometryEval.Kind.CIRCLE_MEASURES, Collections.singletonList(raw(new String(big)))))));
        for (GeometryEval.Kind kind : GeometryEval.Kind.values()) {
            assertEquals(kind, GeometryEval.Kind.fromWire(kind.wire));
            assertTrue(kind.operands <= GeometryEval.MAX_OPERANDS && kind.arity <= 4 && kind.maxCandidates <= 2);
        }
    }

    @Test public void resultIsBoundToItemOrderCandidateLimitsAndArity() throws Exception {
        GeometryEval.Item circle = new GeometryEval.Item(GeometryEval.Kind.CIRCLE_MEASURES, Collections.singletonList(raw("2")));
        GeometryEval.Item length = new GeometryEval.Item(GeometryEval.Kind.LENGTH, Arrays.asList(raw("0"), raw("0"), raw("3"), raw("4")));
        GeometryEval.Request request = new GeometryEval.Request(Arrays.asList(circle, length));
        String c = circle.hash(), l = length.hash();
        GeometryEval.Result result = new GeometryEval.Result(3, "engine", Arrays.asList(
            new GeometryEval.Solution(c, GeometryEval.READY, Collections.singletonList(Arrays.asList(
                exact(c, MathValue.integer("4")), exact(c, MathValue.integer("4")), exact(c, MathValue.integer("4"))))),
            new GeometryEval.Solution(l, GeometryEval.READY, Collections.singletonList(Collections.singletonList(exact(l, MathValue.integer("5")))))));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        result.write(output);
        GeometryEval.Result read = GeometryEval.Result.read(new ByteArrayInputStream(output.toByteArray()));
        read.requireMatches(request, 3);
        assertEquals(MathValue.integer("5"), read.solutions.get(1).candidates.get(0).get(0).value);
        assertThrows(IllegalArgumentException.class, () -> read.requireMatches(request, 4));
        assertThrows(IllegalArgumentException.class, () -> read.requireMatches(new GeometryEval.Request(Arrays.asList(length, circle)), 3));
        // A measurement with the wrong number of outputs is rejected.
        GeometryEval.Result wrongArity = new GeometryEval.Result(3, "engine", Arrays.asList(
            new GeometryEval.Solution(c, GeometryEval.READY, Collections.singletonList(Collections.singletonList(exact(c, MathValue.integer("4"))))),
            new GeometryEval.Solution(l, GeometryEval.TIMEOUT, Collections.emptyList())));
        assertThrows(IllegalArgumentException.class, () -> wrongArity.requireMatches(request, 3));
        // Outputs must carry their item's hash; failed items carry no candidates.
        assertThrows(IllegalArgumentException.class, () -> new GeometryEval.Solution(c, GeometryEval.READY,
            Collections.singletonList(Collections.singletonList(exact(l, MathValue.integer("1"))))));
        assertThrows(IllegalArgumentException.class, () -> new GeometryEval.Solution(c, GeometryEval.UNSUPPORTED,
            Collections.singletonList(Collections.singletonList(exact(c, MathValue.integer("1"))))));
        assertThrows(IOException.class, () -> GeometryEval.Result.read(new ByteArrayInputStream(new byte[GeometryEval.MAX_RESULT_BYTES + 1])));
    }
}
