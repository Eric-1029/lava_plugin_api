// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import org.junit.Test;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;

public class GraphSolveTest {
    private static final double[] NONE = new double[0];

    private GraphSolve.Problem zeros(String input) {
        return new GraphSolve.Problem(GraphSolve.ZEROS, input, "x", "", "", -5, 5, NONE);
    }

    @Test public void requestRoundTripsEveryKindAndKeepsOrder() throws Exception {
        List<GraphSolve.Problem> problems = Arrays.asList(
            zeros("x^2-2"),
            new GraphSolve.Problem(GraphSolve.MAXIMA, "x=y^2", "x", "", "", -1, 1, NONE),
            new GraphSolve.Problem(GraphSolve.LINE, "x^2", "x", "", "", -3, 3, new double[] {0, 1, 1, 0}),
            new GraphSolve.Problem(GraphSolve.CIRCLE, "x", "x", "", "", -2, 2, new double[] {0, 0, 1}),
            new GraphSolve.Problem(GraphSolve.FUNCTION, "x^2", "x", "x=y^2", "y", -2, 2, new double[] {-2, 2}),
            new GraphSolve.Problem(GraphSolve.VALUES, "1/x", "x", "", "", Double.NaN, Double.NaN, new double[] {0, 1}));
        GraphSolve.Request request = new GraphSolve.Request(problems);
        GraphSolve.Request read = GraphSolve.Request.decode(request.encode());
        assertEquals(problems, read.problems);
        assertEquals(problems.get(4).hash(), read.problems.get(4).hash());
        assertNotEquals(zeros("x").hash(), new GraphSolve.Problem(GraphSolve.ZEROS, "x", "y", "", "", -5, 5, NONE).hash());
        byte[] trailing = Arrays.copyOf(request.encode(), request.encode().length + 1);
        assertThrows(IOException.class, () -> GraphSolve.Request.decode(trailing));
    }

    @Test public void resultIsBoundToRequestOrderAndValueAxes() throws Exception {
        GraphSolve.Problem roots = zeros("x^2-2");
        GraphSolve.Problem values = new GraphSolve.Problem(GraphSolve.VALUES, "1/x", "x", "", "", Double.NaN, Double.NaN, new double[] {0, 2});
        GraphSolve.Request request = new GraphSolve.Request(Arrays.asList(roots, values));
        GraphSolve.Result result = new GraphSolve.Result(7, "engine", 5, Arrays.asList(
            new GraphSolve.Solution(GraphSolve.READY, roots.hash(), GraphResult.Y_OF_X, Arrays.asList(
                new CurveBatch.Point(-1.4142, 0, false), new CurveBatch.Point(1.4142, 0, false))),
            new GraphSolve.Solution(GraphSolve.READY, values.hash(), GraphResult.Y_OF_X, Arrays.asList(
                new CurveBatch.Point(0, Double.NaN, false), new CurveBatch.Point(2, .5, false)))));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        result.write(output);
        GraphSolve.Result read = GraphSolve.Result.read(new ByteArrayInputStream(output.toByteArray()));
        read.requireMatches(request, 7);
        assertTrue(Double.isNaN(read.solutions.get(1).points.get(0).y));
        assertThrows(IllegalArgumentException.class, () -> read.requireMatches(request, 8));
        GraphSolve.Request swapped = new GraphSolve.Request(Arrays.asList(values, roots));
        assertThrows(IllegalArgumentException.class, () -> read.requireMatches(swapped, 7));
        GraphSolve.Result wrongAxis = new GraphSolve.Result(7, "engine", 5, Arrays.asList(
            new GraphSolve.Solution(GraphSolve.TIMEOUT, roots.hash(), 0, Collections.emptyList()),
            new GraphSolve.Solution(GraphSolve.READY, values.hash(), GraphResult.Y_OF_X, Arrays.asList(
                new CurveBatch.Point(0, 1, false), new CurveBatch.Point(3, .5, false)))));
        assertThrows(IllegalArgumentException.class, () -> wrongAxis.requireMatches(request, 7));
    }

    @Test public void malformedProblemsAndFailedSolutionsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new GraphSolve.Problem(GraphSolve.ZEROS, "x", "z", "", "", -1, 1, NONE));
        assertThrows(IllegalArgumentException.class, () -> new GraphSolve.Problem(GraphSolve.ZEROS, "x", "x", "", "", 2, 1, NONE));
        assertEquals(1, new GraphSolve.Problem(GraphSolve.ZEROS, "x", "x", "", "", 1, 1, NONE).maxAxis, 0);
        assertThrows(IllegalArgumentException.class, () -> new GraphSolve.Problem(GraphSolve.ZEROS, "x", "x", "", "", -1, 2e8, NONE));
        assertThrows(IllegalArgumentException.class, () -> new GraphSolve.Problem(GraphSolve.LINE, "x", "x", "", "", -1, 1, new double[] {0, 0, 0, 0}));
        assertThrows(IllegalArgumentException.class, () -> new GraphSolve.Problem(GraphSolve.CIRCLE, "x", "x", "", "", -1, 1, new double[] {0, 0, 0}));
        assertThrows(IllegalArgumentException.class, () -> new GraphSolve.Problem(GraphSolve.FUNCTION, "x", "x", "", "", -1, 1, new double[] {0, 1}));
        assertThrows(IllegalArgumentException.class, () -> new GraphSolve.Problem(GraphSolve.ZEROS, "x", "x", "x", "x", -1, 1, NONE));
        assertThrows(IllegalArgumentException.class, () -> new GraphSolve.Problem(GraphSolve.VALUES, "x", "x", "", "", -1, 1, new double[] {0}));
        assertThrows(IllegalArgumentException.class, () -> new GraphSolve.Problem(GraphSolve.VALUES, "x", "x", "", "",
            Double.NaN, Double.NaN, new double[GraphSolve.MAX_VALUES + 1]));
        assertThrows(IllegalArgumentException.class, () -> new GraphSolve.Request(Collections.nCopies(GraphSolve.MAX_PROBLEMS + 1, zeros("x"))));
        char[] big = new char[MathProtocol.MAX_INPUT_CHARS];
        Arrays.fill(big, '1');
        assertThrows(IllegalArgumentException.class, () -> new GraphSolve.Request(Collections.nCopies(5, zeros(new String(big)))));
        String hash = zeros("x").hash();
        assertThrows(IllegalArgumentException.class, () -> new GraphSolve.Solution(GraphSolve.TIMEOUT, hash, 0,
            Collections.singletonList(new CurveBatch.Point(0, 0, false))));
        assertThrows(IllegalArgumentException.class, () -> new GraphSolve.Solution(GraphSolve.READY, hash, 0, Collections.emptyList()));
        assertThrows(IOException.class, () -> GraphSolve.Result.read(new ByteArrayInputStream(new byte[GraphSolve.MAX_RESULT_BYTES + 1])));
    }

    @Test public void fullPointBudgetFitsTheByteBudgetButCannotBeExceeded() throws Exception {
        String hash = zeros("sin(x)").hash();
        List<CurveBatch.Point> many = new ArrayList<>();
        for (int i = 0; i < GraphSolve.MAX_POINTS; i++) many.add(new CurveBatch.Point(i, 0, false));
        List<GraphSolve.Solution> full = Collections.nCopies(GraphSolve.MAX_TOTAL_POINTS / GraphSolve.MAX_POINTS,
            new GraphSolve.Solution(GraphSolve.READY, hash, GraphResult.Y_OF_X, many));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new GraphSolve.Result(1, "engine", 1, full).write(output);
        assertTrue(output.size() <= GraphSolve.MAX_RESULT_BYTES);
        List<GraphSolve.Solution> over = new ArrayList<>(full);
        over.add(new GraphSolve.Solution(GraphSolve.READY, hash, GraphResult.Y_OF_X,
            Collections.singletonList(new CurveBatch.Point(0, 0, false))));
        assertThrows(IllegalArgumentException.class, () -> new GraphSolve.Result(1, "engine", 1, over));
        assertThrows(IllegalArgumentException.class, () -> new GraphSolve.Solution(GraphSolve.READY, hash, GraphResult.Y_OF_X,
            Collections.nCopies(GraphSolve.MAX_POINTS + 1, new CurveBatch.Point(0, 0, false))));
    }
}
