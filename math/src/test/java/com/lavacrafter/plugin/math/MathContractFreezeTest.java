// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import static org.junit.Assert.assertEquals;

import android.os.IBinder;
import com.lavacrafter.plugin.api.ILavaPlugin;
import com.lavacrafter.plugin.api.PluginProtocol;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/**
 * P8 (1.0.0-alpha.1): the released wire contract. Hosts and plugins built against different artifact
 * versions talk through Binder transaction numbers, parameter lists and blob format numbers, so none of
 * them may change; new methods are appended with a new capability minor. Changing anything here is a
 * protocol break and needs a new major (and an update of docs/PROTOCOL.md).
 */
public class MathContractFreezeTest {
    private static final int FIRST = IBinder.FIRST_CALL_TRANSACTION;

    @Test public void protocolVersionsAreFixed() {
        assertEquals(3, PluginProtocol.MAJOR);
        assertEquals(0, PluginProtocol.MINOR);
        assertEquals("com.lavacrafter.math", MathProtocol.CAPABILITY);
        assertEquals(2, MathProtocol.MAJOR);
        assertEquals(9, MathProtocol.MINOR);
    }

    /** Transaction numbers in call order; each method's capability minor is in docs/PROTOCOL.md. */
    @Test public void mathMethodsKeepTheirTransactionNumbers() {
        int[] codes = {
            IMathPlugin.Stub.TRANSACTION_openSession, IMathPlugin.Stub.TRANSACTION_evaluate, IMathPlugin.Stub.TRANSACTION_cancel,
            IMathPlugin.Stub.TRANSACTION_closeSession, IMathPlugin.Stub.TRANSACTION_evaluateExact, IMathPlugin.Stub.TRANSACTION_cancelExact,
            IMathPlugin.Stub.TRANSACTION_evaluateInputs, IMathPlugin.Stub.TRANSACTION_evaluateGraph, IMathPlugin.Stub.TRANSACTION_solveGraphs,
            IMathPlugin.Stub.TRANSACTION_evaluateGeometry, IMathPlugin.Stub.TRANSACTION_analyzeGraph, IMathPlugin.Stub.TRANSACTION_evaluateCurve,
            IMathPlugin.Stub.TRANSACTION_differentiate, IMathPlugin.Stub.TRANSACTION_solveExact,
        };
        for (int i = 0; i < codes.length; i++) assertEquals("transaction " + i, FIRST + i, codes[i]);
        assertEquals(FIRST, IMathEvents.Stub.TRANSACTION_onOpened);
        assertEquals(FIRST + 1, IMathEvents.Stub.TRANSACTION_onEvaluated);
        assertEquals(FIRST + 2, IMathEvents.Stub.TRANSACTION_onError);
        assertEquals(FIRST + 3, IMathEvents.Stub.TRANSACTION_onExactEvaluated);
    }

    @Test public void methodSignaturesAreFixed() {
        assertEquals(Arrays.asList(
            "analyzeGraph(String,long,long,String,String,int,ParcelFileDescriptor)",
            "cancel(String,long)",
            "cancelExact(String,long)",
            "closeSession(String)",
            "differentiate(String,long,long,byte[],int,ParcelFileDescriptor)",
            "evaluate(String,long,long,String,double,double,double,double,int,ParcelFileDescriptor)",
            "evaluateCurve(String,long,long,String,double,double,double,double,double,double,double,double,int,int,ParcelFileDescriptor)",
            "evaluateExact(String,long,long,String,int,ParcelFileDescriptor)",
            "evaluateGeometry(String,long,long,byte[],int,ParcelFileDescriptor)",
            "evaluateGraph(String,long,long,String,String,double,double,double,double,double,double,int,int,ParcelFileDescriptor)",
            "evaluateInputs(String,long,long,String[],int,ParcelFileDescriptor)",
            "openSession(String,IMathEvents)",
            "solveExact(String,long,long,byte[],int,ParcelFileDescriptor)",
            "solveGraphs(String,long,long,byte[],int,ParcelFileDescriptor)"
        ), signatures(IMathPlugin.class));
        assertEquals(Arrays.asList(
            "onError(String,String,String)",
            "onEvaluated(String,long,String)",
            "onExactEvaluated(String,long,String)",
            "onOpened(String,int,String)"
        ), signatures(IMathEvents.class));
        assertEquals(Arrays.asList("getCapability(String,int,int)", "negotiate(int,int)"), signatures(ILavaPlugin.class));
    }

    @Test public void blobFormatsAndStatusCodesAreFixed() {
        assertEquals(1, MathResult.FORMAT);
        assertEquals(1, ScalarBatch.FORMAT);
        assertEquals(1, GraphResult.FORMAT);
        assertEquals(2, CurveBatch.FORMAT);
        assertEquals(1, GraphSolve.FORMAT);
        assertEquals(1, GeometryEval.FORMAT);
        assertEquals(1, GraphAnalysis.FORMAT);
        assertEquals(1, CurveResult.FORMAT);
        assertEquals(1, DerivativeEval.FORMAT);
        assertEquals(1, SolveEval.FORMAT);
        assertEquals(Arrays.asList("EXACT", "APPROXIMATE", "UNDEFINED", "UNSUPPORTED", "UNEVALUATED", "TIMEOUT"), names(MathResult.Status.values()));
        for (int[] statuses : new int[][] {
            {GraphResult.READY, GraphResult.UNSUPPORTED, GraphResult.TIMEOUT},
            {CurveResult.READY, CurveResult.UNSUPPORTED, CurveResult.TIMEOUT},
            {GraphAnalysis.READY, GraphAnalysis.UNSUPPORTED, GraphAnalysis.TIMEOUT},
            {GeometryEval.READY, GeometryEval.UNSUPPORTED, GeometryEval.TIMEOUT},
            {DerivativeEval.READY, DerivativeEval.UNSUPPORTED, DerivativeEval.TIMEOUT},
            {SolveEval.READY, SolveEval.UNSUPPORTED, SolveEval.TIMEOUT},
        }) assertEquals(Arrays.asList(0, 1, 2), Arrays.asList(statuses[0], statuses[1], statuses[2]));
        assertEquals(1, GraphResult.Y_OF_X);
        assertEquals(2, GraphResult.X_OF_Y);
        assertEquals(Arrays.asList(0, 1, 2, 3), Arrays.asList(CurveResult.UNKNOWN, CurveResult.PARAMETRIC, CurveResult.POLAR, CurveResult.IMPLICIT));
    }

    private static List<String> signatures(Class<?> type) {
        List<String> out = new ArrayList<>();
        for (Method method : type.getDeclaredMethods()) {
            StringBuilder s = new StringBuilder(method.getName()).append('(');
            Class<?>[] params = method.getParameterTypes();
            for (int i = 0; i < params.length; i++) s.append(i > 0 ? "," : "").append(params[i].getSimpleName());
            out.add(s.append(')').toString());
        }
        out.sort(null);
        return out;
    }

    private static List<String> names(Enum<?>[] values) {
        List<String> out = new ArrayList<>();
        for (Enum<?> value : values) out.add(value.name());
        return out;
    }
}
