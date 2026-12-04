package io.ql.little.sub;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 极简 JSON 解析器：只用得到 object/array/string/number/bool/null。 */
public final class Json {

    private final String s;
    private int i;
    private int depth;
    private static final int MAX_DEPTH = 64;
    private IllegalArgumentException invalid() { return new IllegalArgumentException("无效的 JSON 数据"); }

    private Json(String s) {
        this.s = s;
    }

    public static Object parse(String text) {
        if (text == null) throw new IllegalArgumentException("无效的 JSON 数据");
        Json p = new Json(text);
        p.ws();
        Object v = p.value();
        p.ws();
        if (p.i != text.length()) throw p.invalid();
        return v;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String text) {
        Object v = parse(text);
        return v instanceof Map ? (Map<String, Object>) v : new LinkedHashMap<String, Object>();
    }

    private void ws() {
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') i++;
            else break;
        }
    }

    private Object value() {
        if (i >= s.length()) throw invalid();
        char c = s.charAt(i);
        if (c == '{' || c == '[') {
            if (++depth > MAX_DEPTH) throw invalid();
            try { return c == '{' ? object() : array(); }
            finally { depth--; }
        }
        if (c == '"') return string();
        if (c == 't' && s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
        if (c == 'f' && s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
        if (c == 'n' && s.startsWith("null", i)) { i += 4; return null; }
        if (c == '-' || (c >= '0' && c <= '9')) return number();
        throw invalid();
    }
    private boolean take(char c) {
        if (i < s.length() && s.charAt(i) == c) { i++; return true; }
        return false;
    }
    private Map<String, Object> object() {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        i++; ws();
        if (take('}')) return m;
        for (;;) {
            String k = string(); ws();
            if (!take(':')) throw invalid();
            ws();
            if (m.containsKey(k)) throw invalid();
            m.put(k, value()); ws();
            if (take('}')) return m;
            if (!take(',')) throw invalid();
            ws();
        }
    }
    private List<Object> array() {
        List<Object> l = new ArrayList<Object>();
        i++; ws();
        if (take(']')) return l;
        for (;;) {
            l.add(value()); ws();
            if (take(']')) return l;
            if (!take(',')) throw invalid();
            ws();
        }
    }
    private String string() {
        if (!take('"')) throw invalid();
        StringBuilder sb = new StringBuilder();
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == '"') return sb.toString();
            if (c < 0x20) throw invalid();
            if (c != '\\') { sb.append(c); continue; }
            if (i == s.length()) throw invalid();
            char e = s.charAt(i++);
            switch (e) {
                case '"': case '\\': case '/': sb.append(e); break;
                case 'n': sb.append('\n'); break;
                case 't': sb.append('\t'); break;
                case 'r': sb.append('\r'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'u':
                    if (i + 4 > s.length()) throw invalid();
                    int code = 0;
                    for (int j = 0; j < 4; j++) {
                        char hex = s.charAt(i++);
                        int digit = hex >= '0' && hex <= '9' ? hex - '0' : hex >= 'a' && hex <= 'f' ? hex - 'a' + 10 : hex >= 'A' && hex <= 'F' ? hex - 'A' + 10 : -1;
                        if (digit < 0) throw invalid();
                        code = (code << 4) | digit;
                    }
                    sb.append((char) code); break;
                default: throw invalid();
            }
        }
        throw invalid();
    }
    private boolean digit() { return i < s.length() && s.charAt(i) >= '0' && s.charAt(i) <= '9'; }
    private Object number() {
        int start = i;
        take('-');
        if (take('0')) { if (digit()) throw invalid(); }
        else {
            if (!digit()) throw invalid();
            while (digit()) i++;
        }
        if (take('.')) {
            if (!digit()) throw invalid();
            while (digit()) i++;
        }
        if (take('e') || take('E')) {
            if (!take('+')) take('-');
            if (!digit()) throw invalid();
            while (digit()) i++;
        }
        String text = s.substring(start, i);
        try {
            if (text.indexOf('.') < 0 && text.indexOf('e') < 0 && text.indexOf('E') < 0) {
                try { return Long.valueOf(text); } catch (NumberFormatException overflow) { }
            }
            return new java.math.BigDecimal(text);
        } catch (NumberFormatException error) { throw invalid(); }
    }

    // ---------- 取值助手 ----------

    public static String str(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v == null ? null : String.valueOf(v);
    }

    public static String str(Map<String, Object> m, String k, String def) {
        String v = str(m, k);
        return v == null || v.length() == 0 ? def : v;
    }

    public static int i(Map<String, Object> m, String k, int def) {
        Object v = m.get(k);
        if (v == null) return def;
        if (v instanceof Number) return ((Number) v).intValue();
        try {
            return (int) Double.parseDouble(String.valueOf(v).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static boolean bool(Map<String, Object> m, String k, boolean def) {
        Object v = m.get(k);
        if (v == null) return def;
        if (v instanceof Boolean) return ((Boolean) v).booleanValue();
        String t = String.valueOf(v).trim();
        return "true".equalsIgnoreCase(t) || "1".equals(t) || "yes".equalsIgnoreCase(t);
    }
}
