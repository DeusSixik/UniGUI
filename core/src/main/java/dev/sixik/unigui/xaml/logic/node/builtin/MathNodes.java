package dev.sixik.unigui.xaml.logic.node.builtin;

import dev.sixik.unigui.xaml.logic.node.*;

import java.util.List;
import java.util.Locale;

/**
 * Числа, логика и текст.
 */
public final class MathNodes {
    /**
     * Операции {@code Math.Compare} в порядке показа.
     */
    public static final List<String> COMPARE_OPERATORS = List.of("==", "!=", "<", "<=", ">", ">=");

    private MathNodes() {
    }

    /**
     * Число из значения: само число либо строка, которую можно прочитать как число.
     *
     * @param value значение
     * @return число или {@code null}
     */
    public static Double asNumber(Object value) {
        if (value instanceof Number number) return number.doubleValue();
        if (value instanceof String text) {
            try {
                return Double.parseDouble(text.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    /**
     * Сравнение {@code Math.Compare}: числовое, если хотя бы одна сторона действительно число, а вторая читается как
     * число; иначе по тексту.
     *
     * @param a        левое значение
     * @param b        правое значение
     * @param operator одна из {@link #COMPARE_OPERATORS}
     * @return результат
     */
    public static boolean compare(Object a, Object b, String operator) {
        Double leftNumber = asNumber(a);
        Double rightNumber = asNumber(b);
        boolean numeric = leftNumber != null && rightNumber != null && (a instanceof Number || b instanceof Number);
        int order;
        if (numeric) {
            // Целые сравниваются точно: у дробного не хватило бы цифр на большие long.
            order = a instanceof Long left && b instanceof Long right ? Long.compare(left, right)
                    : Double.compare(leftNumber, rightNumber);
        } else {
            order = (a == null ? "" : String.valueOf(a)).compareTo(b == null ? "" : String.valueOf(b));
        }
        return switch (operator) {
            case "==" -> order == 0;
            case "!=" -> order != 0;
            case "<" -> order < 0;
            case "<=" -> order <= 0;
            case ">" -> order > 0;
            default -> order >= 0;
        };
    }

    /**
     * Действие над двумя числами.
     */
    public abstract static class Binary extends PureNode {
        @InputPort
        public double a;
        @InputPort
        public double b;
        @OutputPort
        public double result;

        @Override
        protected final void compute() {
            result = apply(a, b);
        }

        protected abstract double apply(double a, double b);
    }

    @GraphNode(id = "Math.Add", title = "Add", category = "Math", sign = "+")
    public static final class Add extends Binary {
        @Override
        protected double apply(double a, double b) {
            return a + b;
        }
    }

    @GraphNode(id = "Math.Subtract", title = "Subtract", category = "Math", sign = "-")
    public static final class Subtract extends Binary {
        @Override
        protected double apply(double a, double b) {
            return a - b;
        }
    }

    @GraphNode(id = "Math.Multiply", title = "Multiply", category = "Math", sign = "×")
    public static final class Multiply extends Binary {
        @Override
        protected double apply(double a, double b) {
            return a * b;
        }
    }

    /**
     * Деление на ноль даёт ноль, а не бесконечность: значение уходит в интерфейс.
     */
    @GraphNode(id = "Math.Divide", title = "Divide", category = "Math", sign = "÷")
    public static final class Divide extends Binary {
        @Override
        protected double apply(double a, double b) {
            return b == 0.0 ? 0.0 : a / b;
        }
    }

    @GraphNode(id = "Math.Compare", title = "Compare", category = "Math")
    public static final class Compare extends PureNode {
        @NodeAttribute(options = {"==", "!=", "<", "<=", ">", ">="}, initial = "==")
        public String op = "==";
        @InputPort
        public Object a;
        @InputPort
        public Object b;
        @OutputPort
        public boolean result;

        @Override
        protected void compute() {
            result = compare(a, b, op);
        }
    }

    @GraphNode(id = "Math.Min", title = "Min", category = "Math", sign = "MIN")
    public static final class Min extends Binary {
        @Override
        protected double apply(double a, double b) {
            return Math.min(a, b);
        }
    }

    @GraphNode(id = "Math.Max", title = "Max", category = "Math", sign = "MAX")
    public static final class Max extends Binary {
        @Override
        protected double apply(double a, double b) {
            return Math.max(a, b);
        }
    }

    /**
     * Остаток всегда со знаком делителя: −1 по модулю 3 — это 2, как нужно для перебора по кругу.
     */
    @GraphNode(id = "Math.Modulo", title = "Remainder", category = "Math", sign = "%")
    public static final class Modulo extends Binary {
        @Override
        protected double apply(double a, double b) {
            return b == 0.0 ? 0.0 : a - b * Math.floor(a / b);
        }
    }

    @GraphNode(id = "Math.Round", title = "Round", category = "Math")
    public static final class Round extends PureNode {
        @InputPort
        public double value;
        @OutputPort
        public int result;

        @Override
        protected void compute() {
            result = (int) Math.round(value);
        }
    }

    @GraphNode(id = "Logic.And", title = "And", category = "Logic", sign = "AND")
    public static final class And extends PureNode {
        @InputPort
        public boolean a;
        @InputPort
        public boolean b;
        @OutputPort
        public boolean result;

        @Override
        protected void compute() {
            result = a && b;
        }
    }

    @GraphNode(id = "Logic.Or", title = "Or", category = "Logic", sign = "OR")
    public static final class Or extends PureNode {
        @InputPort
        public boolean a;
        @InputPort
        public boolean b;
        @OutputPort
        public boolean result;

        @Override
        protected void compute() {
            result = a || b;
        }
    }

    @GraphNode(id = "Logic.Not", title = "Not", category = "Logic", sign = "NOT")
    public static final class Not extends PureNode {
        @InputPort
        public boolean value;
        @OutputPort
        public boolean result;

        @Override
        protected void compute() {
            result = !value;
        }
    }

    /**
     * Выбирает одно из двух значений; тип берётся с подключённого провода.
     */
    @GraphNode(id = "Logic.Select", title = "Select", category = "Logic")
    public static final class Select extends PureNode {
        @InputPort
        public boolean condition;
        @InputPort(type = "T")
        public Object a;
        @InputPort(type = "T")
        public Object b;
        @OutputPort(type = "T")
        public Object result;

        @Override
        protected void compute() {
            result = condition ? a : b;
        }
    }

    @GraphNode(id = "Text.Concat", title = "Concat", category = "Text")
    public static final class Concat extends PureNode {
        @InputPort
        public String a;
        @InputPort
        public String b;
        @OutputPort
        public String result;

        @Override
        protected void compute() {
            result = a + b;
        }
    }

    /**
     * Поиск без учёта регистра; пустая строка есть в любом тексте, поэтому пустой поиск ничего не скрывает.
     */
    @GraphNode(id = "Text.Contains", title = "Contains text", category = "Text")
    public static final class Contains extends PureNode {
        @InputPort
        public String text;
        @InputPort
        public String part;
        @OutputPort
        public boolean result;

        @Override
        protected void compute() {
            result = text.toLowerCase(Locale.ROOT).contains(part.trim().toLowerCase(Locale.ROOT));
        }
    }

    @GraphNode(id = "Text.ToNumber", title = "Text to number", category = "Text")
    public static final class ToNumber extends PureNode {
        @InputPort(type = "string")
        public Object text;
        @OutputPort
        public double value;
        @OutputPort
        public boolean valid;

        @Override
        protected void compute() {
            Double number = asNumber(text);
            value = number == null ? 0.0 : number;
            valid = number != null;
        }
    }
}
