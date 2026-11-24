// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

public final class MathProtocol {
    public static final String CAPABILITY = "com.lavacrafter.math";
    public static final int MAJOR = 2;
    public static final int MINOR = 9;
    public static final int MAX_EXPRESSION_CHARS = 128;
    public static final int MAX_SAMPLES = 2048;
    public static final int MAX_INPUTS = 16;
    public static final int MAX_INPUT_CHARS = 2048;
    public static final int MAX_TOTAL_INPUT_CHARS = 8192;

    public static void validateInputs(String[] inputs) {
        if (inputs == null || inputs.length < 1 || inputs.length > MAX_INPUTS)
            throw new IllegalArgumentException("Invalid scalar input count");
        int total = 0;
        for (String input : inputs) {
            if (input == null || input.length() > MAX_INPUT_CHARS)
                throw new IllegalArgumentException("Scalar input exceeds budget");
            total += input.length();
        }
        if (total > MAX_TOTAL_INPUT_CHARS) throw new IllegalArgumentException("Scalar batch exceeds input budget");
    }
    private MathProtocol() {}
}
