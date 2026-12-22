package app.nexiquar.drive.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** JSON minimale senza dipendenze: Map/List/String/Double/Boolean/null. */
public final class Json {
    private Json() {}

    public static Object parse(String s) {
        Parser p = new Parser(s);
        Object v = p.value();
        p.ws();
        if (p.i < p.s.length()) throw new IllegalArgumentException("JSON: caratteri extra a " + p.i);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> obj(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<>();
    }

    @SuppressWarnings("unchecked")
    public static List<Object> arr(Object o) {
        return o instanceof List ? (List<Object>) o : new ArrayList<>();
    }

    public static String str(Object o) { return o == null ? null : String.valueOf(o); }
    public static String str(Object o, String def) { String v = str(o); return v == null ? def : v; }
    public static boolean bool(Object o) { return Boolean.TRUE.equals(o); }
    public static long lng(Object o) {
        if (o instanceof Number) return ((Number) o).longValue();
        try { return Long.parseLong(String.valueOf(o)); } catch (Exception e) { return 0; }
    }

    public static String stringify(Object v) { StringBuilder b = new StringBuilder(); write(b, v, 0, true); return b.toString(); }
    public static String compact(Object v) { StringBuilder b = new StringBuilder(); write(b, v, 0, false); return b.toString(); }

    private static void write(StringBuilder b, Object v, int depth, boolean pretty) {
        if (v == null) { b.append("null"); return; }
        if (v instanceof String) { quote(b, (String) v); return; }
        if (v instanceof Boolean) { b.append(v); return; }
        if (v instanceof Number) {
            double d = ((Number) v).doubleValue();
            if (d == Math.rint(d) && Math.abs(d) < 9.007199254740992E15) b.append(Long.toString((long) d));
            else b.append(v.toString());
            return;
        }
        if (v instanceof Map) {
            Map<?, ?> m = (Map<?, ?>) v;
            if (m.isEmpty()) { b.append("{}"); return; }
            b.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (!first) b.append(',');
                first = false;
                if (pretty) { b.append('\n'); indent(b, depth + 1); }
                quote(b, String.valueOf(e.getKey()));
                b.append(':');
                if (pretty) b.append(' ');
                write(b, e.getValue(), depth + 1, pretty);
            }
            if (pretty) { b.append('\n'); indent(b, depth); }
            b.append('}');
            return;
        }
        if (v instanceof List) {
            List<?> l = (List<?>) v;
            if (l.isEmpty()) { b.append("[]"); return; }
            b.append('[');
            boolean first = true;
            for (Object e : l) {
                if (!first) b.append(',');
                first = false;
                if (pretty) { b.append('\n'); indent(b, depth + 1); }
                write(b, e, depth + 1, pretty);
            }
            if (pretty) { b.append('\n'); indent(b, depth); }
            b.append(']');
            return;
        }
        quote(b, String.valueOf(v));
    }

    private static void indent(StringBuilder b, int depth) { for (int i = 0; i < depth; i++) b.append("  "); }

    private static void quote(StringBuilder b, String s) {
        b.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                case '\b': b.append("\\b"); break;
                case '\f': b.append("\\f"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        b.append('"');
    }

    private static final class Parser {
        final String s; int i;
        Parser(String s) { this.s = s == null ? "" : s; }
        void ws() { while (i < s.length() && " \t\n\r".indexOf(s.charAt(i)) >= 0) i++; }
        char peek() { ws(); if (i >= s.length()) throw new IllegalArgumentException("JSON troncato"); return s.charAt(i); }
        Object value() {
            char c = peek();
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == '"') return string();
            if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            return number();
        }
        Map<String, Object> object() {
            Map<String, Object> m = new LinkedHashMap<>();
            i++; // {
            if (peek() == '}') { i++; return m; }
            for (;;) {
                String k = string();
                if (peek() != ':') throw new IllegalArgumentException("JSON: atteso : a " + i);
                i++;
                m.put(k, value());
                char c = peek();
                if (c == '}') { i++; return m; }
                if (c != ',') throw new IllegalArgumentException("JSON: atteso , a " + i);
                i++;
            }
        }
        List<Object> array() {
            List<Object> l = new ArrayList<>();
            i++; // [
            if (peek() == ']') { i++; return l; }
            for (;;) {
                l.add(value());
                char c = peek();
                if (c == ']') { i++; return l; }
                if (c != ',') throw new IllegalArgumentException("JSON: atteso , a " + i);
                i++;
            }
        }
        String string() {
            if (peek() != '"') throw new IllegalArgumentException("JSON: attesa stringa a " + i);
            i++;
            StringBuilder b = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return b.toString();
                if (c == '\\') {
                    if (i >= s.length()) break;
                    char e = s.charAt(i++);
                    switch (e) {
                        case '"': b.append('"'); break;
                        case '\\': b.append('\\'); break;
                        case '/': b.append('/'); break;
                        case 'b': b.append('\b'); break;
                        case 'f': b.append('\f'); break;
                        case 'n': b.append('\n'); break;
                        case 'r': b.append('\r'); break;
                        case 't': b.append('\t'); break;
                        case 'u':
                            int cp = Integer.parseInt(s.substring(i, i + 4), 16);
                            i += 4;
                            if (Character.isHighSurrogate((char) cp) && i + 6 <= s.length()
                                    && s.charAt(i) == '\\' && s.charAt(i + 1) == 'u') {
                                int lo = Integer.parseInt(s.substring(i + 2, i + 6), 16);
                                if (Character.isLowSurrogate((char) lo)) {
                                    b.appendCodePoint(Character.toCodePoint((char) cp, (char) lo));
                                    i += 6;
                                    break;
                                }
                            }
                            b.append((char) cp);
                            break;
                        default: throw new IllegalArgumentException("JSON: escape non valido");
                    }
                } else b.append(c);
            }
            throw new IllegalArgumentException("JSON: stringa non chiusa");
        }
        Double number() {
            int start = i;
            while (i < s.length() && "-+0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (start == i) throw new IllegalArgumentException("JSON: valore non valido a " + i);
            return Double.parseDouble(s.substring(start, i));
        }
    }
}
