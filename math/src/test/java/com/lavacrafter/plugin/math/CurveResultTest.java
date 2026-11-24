// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import org.junit.Test;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;

public class CurveResultTest {
    private static final String INPUT = "(\\cos t, \\sin t)";
    private static CurveResult result(int status, int kind, String parameter, List<CurveBatch.Point> points) {
        return new CurveResult(5, CurveResult.hashInput(INPUT), "test", status, kind, parameter, 0, 6.5, -2, 2, -1, 1, 7, points);
    }
    private static CurveBatch.Point p(double x, double y, boolean connected) { return new CurveBatch.Point(x, y, connected); }

    @Test public void runsOfPointsRoundTripAndBindTheRequest() throws Exception {
        List<CurveBatch.Point> points = Arrays.asList(p(1, 0, false), p(0, 1, true), p(-1, 0, true), p(5, 5, false), p(5, 6, true));
        CurveResult written = result(CurveResult.READY, CurveResult.PARAMETRIC, "t", points);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        written.write(output);
        CurveResult read = CurveResult.read(new ByteArrayInputStream(output.toByteArray()));
        assertEquals(CurveResult.PARAMETRIC, read.kind);
        assertEquals("t", read.parameter);
        assertEquals(5, read.points.size());
        assertFalse(read.points.get(3).connected);
        assertEquals(-1.0, read.points.get(2).x, 0.0);
        read.requireMatches(INPUT, 5, 0, 6.5, -2, 2, -1, 1);
        try { read.requireMatches(INPUT, 5, 0, 6.5, -2, 2, -1, 2); fail(); } catch (IllegalStateException expected) { }
        try { read.requireMatches("(t, t)", 5, 0, 6.5, -2, 2, -1, 1); fail(); } catch (IllegalStateException expected) { }
    }

    @Test public void kindsParametersAndStatusesAreConsistent() {
        result(CurveResult.READY, CurveResult.POLAR, "θ", Collections.emptyList());
        result(CurveResult.READY, CurveResult.IMPLICIT, "", Collections.emptyList());
        result(CurveResult.UNSUPPORTED, CurveResult.UNKNOWN, "", Collections.emptyList());
        for (Runnable bad : Arrays.<Runnable>asList(
                () -> result(CurveResult.READY, CurveResult.UNKNOWN, "", Collections.emptyList()),
                () -> result(CurveResult.TIMEOUT, CurveResult.IMPLICIT, "", Collections.emptyList()),
                () -> result(CurveResult.READY, CurveResult.POLAR, "t", Collections.emptyList()),
                () -> result(CurveResult.READY, CurveResult.IMPLICIT, "x", Collections.emptyList()),
                () -> result(CurveResult.UNSUPPORTED, CurveResult.UNKNOWN, "", Collections.singletonList(p(0, 0, false))),
                () -> result(CurveResult.READY, CurveResult.PARAMETRIC, "t", Collections.singletonList(p(0, 0, true))),
                () -> result(CurveResult.READY, CurveResult.PARAMETRIC, "t", Collections.singletonList(p(Double.NaN, 0, false)))))
            try { bad.run(); fail(); } catch (IllegalArgumentException expected) { }
    }

    @Test public void requestsAreBounded() {
        CurveResult.validateRequest(INPUT, 0, 6.3, -10, 10, -10, 10, .02, .02, 4096, 2000);
        Object[][] bad = {
            {"", 0.0, 1.0, .02, 4096}, {INPUT, 1.0, 0.0, .02, 4096}, {INPUT, 0.0, 2e6, .02, 4096},
            {INPUT, 0.0, 1.0, 0.0, 4096}, {INPUT, 0.0, 1.0, 1e-6, 4096}, {INPUT, 0.0, 1.0, .02, 1}, {INPUT, 0.0, 1.0, .02, 16385}};
        for (Object[] b : bad)
            try { CurveResult.validateRequest((String) b[0], (double) b[1], (double) b[2], -10, 10, -10, 10, (double) b[3], .02, (int) b[4], 2000); fail(Arrays.toString(b)); }
            catch (IllegalArgumentException expected) { }
    }

    @Test public void truncatedOrTrailingBytesAreRejected() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        result(CurveResult.READY, CurveResult.IMPLICIT, "", Collections.singletonList(p(0, 0, false))).write(output);
        byte[] bytes = output.toByteArray();
        try { CurveResult.read(new ByteArrayInputStream(Arrays.copyOf(bytes, bytes.length - 3))); fail(); } catch (IOException expected) { }
        try { CurveResult.read(new ByteArrayInputStream(Arrays.copyOf(bytes, bytes.length + 1))); fail(); } catch (IOException expected) { }
    }
}
