// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import org.junit.Test;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;

public class SolveEvalTest {
    private static final SolveEval.Request LINE = new SolveEval.Request(GraphSolve.LINE, "y=x^2", "x", "", "x", -5, 5,
        Arrays.asList(GeometryEval.Operand.raw("0"), GeometryEval.Operand.raw("1"), GeometryEval.Operand.raw("1"), GeometryEval.Operand.approximate(2)));

    private static MathResult exact(String hash, MathValue value, String approximation) {
        return new MathResult(5, hash, "test", MathResult.Status.EXACT, value, approximation, 53, "real", Collections.emptyList(), "");
    }

    @Test public void requestsEncodeCanonicallyAndCheckTheirShape() throws Exception {
        SolveEval.Request decoded = SolveEval.Request.decode(LINE.encode());
        assertEquals(LINE, decoded);
        assertEquals(LINE.hash(), decoded.hash());
        assertNotEquals(LINE.hash(), new SolveEval.Request(GraphSolve.LINE, "y=x^2", "x", "", "x", -5, 4, LINE.operands).hash());
        SolveEval.Request zeros = new SolveEval.Request(GraphSolve.ZEROS, "y=x^2-2", "x", "", "x", 0, 0, Collections.emptyList());
        assertEquals(zeros, SolveEval.Request.decode(zeros.encode()));
        new SolveEval.Request(GraphSolve.FUNCTION, "y=x^2", "x", "y=x+1", "x", -5, 5, Collections.emptyList());
        // Operand counts per kind, a second function only for FUNCTION, a valid range, no VALUES kind.
        assertThrows(IllegalArgumentException.class, () -> new SolveEval.Request(GraphSolve.CIRCLE, "y=x", "x", "", "x", 0, 1, LINE.operands));
        assertThrows(IllegalArgumentException.class, () -> new SolveEval.Request(GraphSolve.FUNCTION, "y=x", "x", "", "x", 0, 1, Collections.emptyList()));
        assertThrows(IllegalArgumentException.class, () -> new SolveEval.Request(GraphSolve.ZEROS, "y=x", "x", "y=1", "x", 0, 1, Collections.emptyList()));
        assertThrows(IllegalArgumentException.class, () -> new SolveEval.Request(GraphSolve.ZEROS, "y=x", "x", "", "x", 1, 0, Collections.emptyList()));
        assertThrows(IllegalArgumentException.class, () -> new SolveEval.Request(GraphSolve.ZEROS, "y=x", "x", "", "x", 0, Double.NaN, Collections.emptyList()));
        assertThrows(IllegalArgumentException.class, () -> new SolveEval.Request(GraphSolve.VALUES, "y=x", "x", "", "x", 0, 1, Collections.emptyList()));
        byte[] trailing = Arrays.copyOf(LINE.encode(), LINE.encode().length + 1);
        assertThrows(IOException.class, () -> SolveEval.Request.decode(trailing));
    }

    @Test public void exactSolutionsAndExclusionsRoundTrip() throws Exception {
        String hash = LINE.hash();
        MathValue root5 = MathValue.apply(MathValue.Operator.POWER, Arrays.asList(MathValue.integer("5"), MathValue.rational("1", "2")));
        SolveEval.Solution golden = new SolveEval.Solution(exact(hash, root5, "2.23606797749979"), exact(hash, MathValue.integer("2"), "2.0"), 1e-16);
        SolveEval written = new SolveEval(5, hash, "test", SolveEval.READY, GraphResult.Y_OF_X, true, 9,
            Collections.singletonList(golden), Collections.singletonList(exact(hash, MathValue.integer("1"), "1.0")));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        written.write(output);
        SolveEval read = SolveEval.read(new ByteArrayInputStream(output.toByteArray()));
        read.requireMatches(LINE, 5);
        assertTrue(read.complete);
        assertEquals(root5, read.solutions.get(0).x.value);
        assertEquals(1e-16, read.solutions.get(0).residual, 0);
        assertEquals(MathValue.integer("1"), read.excluded.get(0).value);
        assertThrows(IllegalArgumentException.class, () -> read.requireMatches(LINE, 6));
        output.write(0);
        assertThrows(IOException.class, () -> SolveEval.read(new ByteArrayInputStream(output.toByteArray())));
    }

    @Test public void inconsistentResultsAreRejected() {
        String hash = LINE.hash();
        MathResult undefined = new MathResult(5, hash, "test", MathResult.Status.UNDEFINED, null, null, 0, "real", Collections.emptyList(), "");
        MathResult one = exact(hash, MathValue.integer("1"), "1.0");
        // A solution has real coordinates and a finite residual.
        assertThrows(IllegalArgumentException.class, () -> new SolveEval.Solution(undefined, one, 0));
        assertThrows(IllegalArgumentException.class, () -> new SolveEval.Solution(one, one, Double.NaN));
        // Failures carry nothing; results of another request are rejected.
        assertThrows(IllegalArgumentException.class, () -> new SolveEval(5, hash, "test", SolveEval.UNSUPPORTED, GraphResult.Y_OF_X, true, 1,
            Collections.emptyList(), Collections.emptyList()));
        MathResult other = exact("0".repeat(64), MathValue.integer("1"), "1.0");
        assertThrows(IllegalArgumentException.class, () -> new SolveEval(5, hash, "test", SolveEval.READY, GraphResult.Y_OF_X, true, 1,
            Collections.singletonList(new SolveEval.Solution(other, other, 0)), Collections.emptyList()));
        new SolveEval(5, hash, "test", SolveEval.TIMEOUT, GraphResult.Y_OF_X, false, 1, Collections.emptyList(), Collections.emptyList()).requireMatches(LINE, 5);
    }
}
