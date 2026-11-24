// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import org.junit.Test;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;

public class GraphResultTest {
    private GraphResult result(List<CurveBatch.Point> points, double domainMin) {
        return new GraphResult(4, GraphResult.hashInput("x=y^2", "x"), "test", GraphResult.READY,
            "y^2", "y", GraphResult.X_OF_Y, -2, 2, -10, 10, domainMin, Double.NaN, 10, points);
    }
    @Test public void fullProductionBudgetRoundTripsAndBindsDefaultVariable() throws Exception {
        List<CurveBatch.Point> points = new ArrayList<>();
        for (int i = 0; i < GraphResult.MAX_SAMPLES; i++) {
            double axis = -2 + 4.0 * i / (GraphResult.MAX_SAMPLES - 1);
            points.add(new CurveBatch.Point(axis, axis * axis, i > 0));
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        result(points, Double.NaN).write(output);
        assertTrue(output.size() < GraphResult.MAX_BYTES);
        GraphResult read = GraphResult.read(new ByteArrayInputStream(output.toByteArray()));
        assertEquals(GraphResult.MAX_SAMPLES, read.points.size());
        assertEquals("y", read.variable); assertEquals(GraphResult.X_OF_Y, read.orientation);
        assertNotEquals(GraphResult.hashInput("x", "x"), GraphResult.hashInput("x", "y"));
        output.write(0);
        assertThrows(IOException.class, () -> GraphResult.read(new ByteArrayInputStream(output.toByteArray())));
    }
    @Test public void domainAndDiscontinuitiesCannotBeForged() {
        List<CurveBatch.Point> valid = Arrays.asList(new CurveBatch.Point(-2, Double.NaN, false),
                new CurveBatch.Point(0, 0, false), new CurveBatch.Point(2, 4, true));
        assertEquals(3, result(valid, 0).points.size());
        assertThrows(IllegalArgumentException.class, () -> result(Arrays.asList(
                new CurveBatch.Point(-2, 4, false), new CurveBatch.Point(2, 4, true)), 0));
        assertThrows(IllegalArgumentException.class, () -> result(Arrays.asList(
                new CurveBatch.Point(-2, Double.NaN, false), new CurveBatch.Point(2, 4, true)), 0));
        assertThrows(IllegalArgumentException.class, () -> result(Arrays.asList(
                new CurveBatch.Point(2, 4, false), new CurveBatch.Point(-2, 4, false)), Double.NaN));
    }
    @Test public void requestsAndMalformedStreamsAreBounded() {
        assertThrows(IllegalArgumentException.class, () -> GraphResult.validateRequest("x", "z", -2, 2, -2, 2,
                Double.NaN, Double.NaN, 2, 2000));
        assertThrows(IllegalArgumentException.class, () -> GraphResult.validateRequest("x", "x", -2, 2, -2, 2,
                2, -2, 2, 2000));
        assertThrows(IllegalArgumentException.class, () -> GraphResult.validateRequest("x", "x", -2, 2, -2, 2,
                Double.NaN, Double.NaN, 16385, 2000));
        assertThrows(IOException.class, () -> GraphResult.read(new ByteArrayInputStream(new byte[GraphResult.MAX_BYTES + 1])));
    }
}
