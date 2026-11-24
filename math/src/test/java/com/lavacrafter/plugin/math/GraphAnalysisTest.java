// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import org.junit.Test;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;

public class GraphAnalysisTest {
    private static final String INPUT = "(x^2-1)/(x-1)";
    private GraphAnalysis analysis(List<GraphAnalysis.Condition> conditions, List<GraphAnalysis.Hole> holes) {
        return new GraphAnalysis(3, GraphResult.hashInput(INPUT, "x"), "test", GraphAnalysis.READY, "x", GraphResult.Y_OF_X,
            true, 10, conditions, holes);
    }

    @Test public void conditionsAndExactHolesRoundTripAndBindTheInput() throws Exception {
        GraphAnalysis written = analysis(
            Collections.singletonList(new GraphAnalysis.Condition(GraphAnalysis.NOT_EQUAL, MathValue.integer("1"), 1)),
            Collections.singletonList(new GraphAnalysis.Hole(MathValue.integer("1"), MathValue.integer("2"), 1, 2)));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        written.write(output);
        GraphAnalysis read = GraphAnalysis.read(new ByteArrayInputStream(output.toByteArray()));
        assertEquals(written.conditions, read.conditions);
        assertEquals(written.holes, read.holes);
        assertTrue(read.complete);
        read.requireMatches(INPUT, "x", 3);
        assertThrows(IllegalStateException.class, () -> read.requireMatches(INPUT, "y", 3));
        assertThrows(IllegalStateException.class, () -> read.requireMatches(INPUT, "x", 4));
        output.write(0);
        assertThrows(IOException.class, () -> GraphAnalysis.read(new ByteArrayInputStream(output.toByteArray())));
    }

    @Test public void approximateValuesAndOverfullOrFailedResultsAreRejected() {
        assertThrows(IllegalArgumentException.class, () ->
            new GraphAnalysis.Condition(GraphAnalysis.NOT_EQUAL, MathValue.decimalValue("1.0"), 1));
        assertThrows(IllegalArgumentException.class, () -> new GraphAnalysis.Condition(0, MathValue.integer("1"), 1));
        assertThrows(IllegalArgumentException.class, () ->
            new GraphAnalysis.Hole(MathValue.integer("1"), MathValue.integer("2"), 1, Double.NaN));
        List<GraphAnalysis.Hole> many = new ArrayList<>();
        for (int i = 0; i <= GraphAnalysis.MAX_HOLES; i++) many.add(new GraphAnalysis.Hole(MathValue.integer("" + i), MathValue.integer("0"), i, 0));
        assertThrows(IllegalArgumentException.class, () -> analysis(Collections.emptyList(), many));
        assertThrows(IllegalArgumentException.class, () -> new GraphAnalysis(3, GraphResult.hashInput(INPUT, "x"), "test",
            GraphAnalysis.TIMEOUT, "x", GraphResult.Y_OF_X, true, 10, Collections.emptyList(), Collections.emptyList()));
    }

    /** An analysis over the byte budget writes nothing, so no partial result reaches the host's file. */
    @Test public void anOverBudgetAnalysisWritesNothing() {
        StringBuilder digits = new StringBuilder("1");
        while (digits.length() < 4000) digits.append('7');
        MathValue large = MathValue.integer(digits.toString());
        List<GraphAnalysis.Condition> conditions = new ArrayList<>();
        List<GraphAnalysis.Hole> holes = new ArrayList<>();
        for (int i = 0; i < GraphAnalysis.MAX_CONDITIONS; i++) conditions.add(new GraphAnalysis.Condition(GraphAnalysis.NOT_EQUAL, large, i));
        for (int i = 0; i < GraphAnalysis.MAX_HOLES; i++) holes.add(new GraphAnalysis.Hole(large, large, i, 1));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertThrows(IOException.class, () -> analysis(conditions, holes).write(output));
        assertEquals(0, output.size());
    }
}
