// SPDX-License-Identifier: Apache-2.0
package com.lavacrafter.plugin.math;

import java.util.*;

public final class MathValue {
    public enum Kind { INTEGER, RATIONAL, SYMBOL, APPLY, DECIMAL }
    public enum Operator { PLUS, TIMES, POWER, SQRT, SIN, COS, TAN, EXP, LOG, ABS }
    public final Kind kind;
    public final String text;
    public final String denominator;
    public final Operator operator;
    public final List<MathValue> arguments;

    public MathValue(Kind kind, String text, String denominator, Operator operator, List<MathValue> arguments) {
        this.kind = Objects.requireNonNull(kind);
        this.text = Objects.requireNonNull(text);
        this.denominator = Objects.requireNonNull(denominator);
        this.operator = operator;
        this.arguments = Collections.unmodifiableList(new ArrayList<>(arguments));
        switch (kind) {
            case INTEGER: require(isInteger(text) && denominator.isEmpty() && operator == null && arguments.isEmpty()); break;
            case RATIONAL: require(isInteger(text) && denominator.length() <= 4096 && denominator.matches("[1-9][0-9]*") && operator == null && arguments.isEmpty()); break;
            case SYMBOL: require(Arrays.asList("Pi", "E", "x").contains(text) && denominator.isEmpty() && operator == null && arguments.isEmpty()); break;
            case DECIMAL: require(decimal(text) && denominator.isEmpty() && operator == null && arguments.isEmpty()); break;
            case APPLY:
                require(text.isEmpty() && denominator.isEmpty() && operator != null);
                int n = arguments.size();
                require(operator == Operator.PLUS || operator == Operator.TIMES ? n >= 2 && n <= 64 :
                    operator == Operator.POWER ? n == 2 : operator == Operator.LOG ? n == 1 || n == 2 : n == 1);
                break;
        }
        validate(this, 0, new int[] {0});
    }
    public static MathValue integer(String value) { return new MathValue(Kind.INTEGER, value, "", null, Collections.emptyList()); }
    public static MathValue rational(String numerator, String denominator) { return new MathValue(Kind.RATIONAL, numerator, denominator, null, Collections.emptyList()); }
    public static MathValue symbol(String name) { return new MathValue(Kind.SYMBOL, name, "", null, Collections.emptyList()); }
    public static MathValue decimalValue(String value) { return new MathValue(Kind.DECIMAL, value, "", null, Collections.emptyList()); }
    public static MathValue apply(Operator op, List<MathValue> values) { return new MathValue(Kind.APPLY, "", "", op, values); }
    public boolean hasDecimal() { return kind == Kind.DECIMAL || arguments.stream().anyMatch(MathValue::hasDecimal); }
    private static void validate(MathValue value, int depth, int[] count) {
        require(depth <= 32 && ++count[0] <= 256);
        for (MathValue child : value.arguments) validate(Objects.requireNonNull(child), depth + 1, count);
    }
    private static boolean isInteger(String value) { return value.length() <= 4096 && value.matches("-?(0|[1-9][0-9]*)") && !value.equals("-0"); }
    public static boolean decimal(String value) {
        if (value.length() > 128 || !value.matches("-?[0-9]+(\\.[0-9]+)?([eE][+-]?[0-9]{1,4})?")) return false;
        try { return Double.isFinite(Double.parseDouble(value)); } catch (NumberFormatException e) { return false; }
    }
    private static void require(boolean valid) { if (!valid) throw new IllegalArgumentException("Invalid mathematical value"); }
    @Override public boolean equals(Object other) {
        if (!(other instanceof MathValue)) return false;
        MathValue v = (MathValue) other;
        return kind == v.kind && text.equals(v.text) && denominator.equals(v.denominator) && operator == v.operator && arguments.equals(v.arguments);
    }
    @Override public int hashCode() { return Objects.hash(kind, text, denominator, operator, arguments); }
    @Override public String toString() {
        return kind == Kind.APPLY ? operator + arguments.toString() : kind + "(" + text + (denominator.isEmpty() ? "" : "/" + denominator) + ")";
    }
}
