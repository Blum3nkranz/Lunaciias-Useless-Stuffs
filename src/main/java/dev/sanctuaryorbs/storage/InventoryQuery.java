package dev.sanctuaryorbs.storage;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.function.Predicate;

/** Immutable compiled query. Spaces belong to a term; only explicit && / || are operators. */
public final class InventoryQuery {
    private final Predicate<String> predicate;
    private final boolean ignoreCase;
    public final String error;

    private InventoryQuery(Predicate<String> predicate, boolean ignoreCase, String error) {
        this.predicate = predicate;
        this.ignoreCase = ignoreCase;
        this.error = error;
    }

    public boolean matches(String text) {
        return predicate.test(ignoreCase ? text.toLowerCase(Locale.ROOT) : text);
    }

    public static InventoryQuery compile(String text, boolean ignoreCase) {
        if (text == null || text.isBlank()) return new InventoryQuery(s -> false, ignoreCase, "");
        try {
            var p = new Logic(ignoreCase ? text.toLowerCase(Locale.ROOT) : text);
            var rule = p.or();
            p.space();
            if (p.i != p.s.length()) throw new IllegalArgumentException();
            return new InventoryQuery(rule, ignoreCase, "");
        } catch (IllegalArgumentException e) {
            return new InventoryQuery(s -> false, ignoreCase, "search.invalid");
        }
    }

    private static final class Logic {
        final String s;
        int i, depth;

        Logic(String s) {
            this.s = s;
        }

        void space() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        boolean take(String token) {
            space();
            if (!s.startsWith(token, i)) return false;
            i += token.length();
            return true;
        }

        Predicate<String> or() {
            var a = and();
            while (take("||")) {
                var left = a;
                var right = and();
                a = t -> left.test(t) || right.test(t);
            }
            return a;
        }

        Predicate<String> and() {
            var a = term();
            while (take("&&")) {
                var left = a;
                var right = term();
                a = t -> left.test(t) && right.test(t);
            }
            return a;
        }

        Predicate<String> term() {
            space();
            if (++depth > 32) throw new IllegalArgumentException();
            try {
                if (take("(")) {
                    var p = or();
                    if (!take(")")) throw new IllegalArgumentException();
                    return p;
                }
                StringBuilder word = new StringBuilder();
                boolean quote = false;
                while (i < s.length()) {
                    char c = s.charAt(i);
                    if (c == '"') {
                        quote = !quote;
                        i++;
                        continue;
                    }
                    if (c == '\\' && quote && i + 1 < s.length()) {
                        word.append(s.charAt(++i));
                        i++;
                        continue;
                    }
                    if (!quote
                            && (c == '('
                                    || c == ')'
                                    || s.startsWith("&&", i)
                                    || s.startsWith("||", i))) break;
                    word.append(c);
                    i++;
                }
                String value = word.toString().strip();
                if (quote || value.isEmpty()) throw new IllegalArgumentException();
                return t -> t.contains(value);
            } finally {
                depth--;
            }
        }
    }

    /** No script engine. Inspired by NoammAddons' CC0 calculator operators and suffixes. */
    public static String calculate(String text) {
        if (text == null
                || text.length() > 512
                || !text.matches("(?i)[\\d\\s.+*/x()kmbt\\-]+")
                || !text.matches(".*\\d.*")) return "";
        try {
            var p = new MathParser(text);
            double n = p.sum();
            p.space();
            if (p.i != text.length() || !Double.isFinite(n)) return "";
            return BigDecimal.valueOf(n).stripTrailingZeros().toPlainString();
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    private static final class MathParser {
        final String s;
        int i, depth;

        MathParser(String s) {
            this.s = s;
        }

        void space() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        boolean take(char c) {
            space();
            if (i == s.length() || Character.toLowerCase(s.charAt(i)) != c) return false;
            i++;
            return true;
        }

        double sum() {
            double n = product();
            for (; ; ) {
                if (take('+')) n += product();
                else if (take('-')) n -= product();
                else return n;
            }
        }

        double product() {
            double n = atom();
            for (; ; ) {
                if (take('*') || take('x')) n *= atom();
                else if (take('/')) {
                    double divisor = atom();
                    if (divisor == 0) throw new IllegalArgumentException();
                    n /= divisor;
                } else return n;
            }
        }

        double atom() {
            if (++depth > 32) throw new IllegalArgumentException();
            try {
                if (take('-')) return -atom();
                if (take('+')) return atom();
                if (take('(')) {
                    double n = sum();
                    if (!take(')')) throw new IllegalArgumentException();
                    return n;
                }
                space();
                int start = i;
                while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.'))
                    i++;
                double n = Double.parseDouble(s.substring(start, i));
                if (take('k')) n *= 1e3;
                else if (take('m')) n *= 1e6;
                else if (take('b')) n *= 1e9;
                else if (take('t')) n *= 1e12;
                return n;
            } finally {
                depth--;
            }
        }
    }
}
