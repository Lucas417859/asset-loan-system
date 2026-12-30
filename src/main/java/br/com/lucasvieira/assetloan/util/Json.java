package br.com.lucasvieira.assetloan.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JSON minimo, escrito a mao para este projeto de estudo (sem biblioteca externa).
 * Suporta objetos, arrays, strings, numeros, booleanos e null.
 * Limitacao conhecida: nao e um parser JSON completo de producao (ex.: nao valida
 * todos os casos extremos da RFC 8259). Para producao, usar Jackson/Gson.
 */
public final class Json {
    private Json() {}

    public static Map<String, Object> parseObject(String text) {
        if (text == null || text.isBlank()) return new LinkedHashMap<>();
        Object v = new Parser(text).parseValue();
        if (!(v instanceof Map)) throw new IllegalArgumentException("Corpo da requisicao deve ser um objeto JSON");
        @SuppressWarnings("unchecked") Map<String, Object> map = (Map<String, Object>) v;
        return map;
    }

    public static String escape(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                case '\b' -> b.append("\\b");
                case '\f' -> b.append("\\f");
                default -> {
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
                }
            }
        }
        return b.toString();
    }

    /** Retorna a string entre aspas (escapada) ou o literal null. */
    public static String quote(String s) { return s == null ? "null" : "\"" + escape(s) + "\""; }

    public static String getString(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v == null ? null : String.valueOf(v).trim();
    }
    public static Long getLong(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (v == null) return null;
        if (v instanceof Number n) return n.longValue();
        try { return Long.parseLong(String.valueOf(v).trim()); }
        catch (NumberFormatException e) { throw new IllegalArgumentException("Campo '" + key + "' deve ser um numero inteiro"); }
    }
    public static Integer getInt(Map<String, Object> m, String key) {
        Long v = getLong(m, key); return v == null ? null : v.intValue();
    }
    public static boolean getBoolean(Map<String, Object> m, String key, boolean fallback) {
        Object v = m.get(key);
        if (v == null) return fallback;
        if (v instanceof Boolean b) return b;
        return Boolean.parseBoolean(String.valueOf(v));
    }

    private static final class Parser {
        private final String s; private int i;
        Parser(String s) { this.s = s; }
        Object parseValue() { skip(); Object v = value(); skip(); return v; }
        private void skip() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        private char peek() { if (i >= s.length()) throw new IllegalArgumentException("JSON incompleto"); return s.charAt(i); }
        private Object value() {
            skip(); char c = peek();
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == '"') return string();
            if (c == 't') { expect("true"); return Boolean.TRUE; }
            if (c == 'f') { expect("false"); return Boolean.FALSE; }
            if (c == 'n') { expect("null"); return null; }
            return number();
        }
        private void expect(String lit) {
            if (!s.startsWith(lit, i)) throw new IllegalArgumentException("JSON invalido na posicao " + i);
            i += lit.length();
        }
        private Map<String, Object> object() {
            Map<String, Object> m = new LinkedHashMap<>(); i++; skip();
            if (peek() == '}') { i++; return m; }
            while (true) {
                skip(); String k = string(); skip();
                if (peek() != ':') throw new IllegalArgumentException("Esperado ':' em objeto JSON");
                i++; m.put(k, value()); skip();
                char c = peek(); i++;
                if (c == '}') return m;
                if (c != ',') throw new IllegalArgumentException("Esperado ',' ou '}' em objeto JSON");
            }
        }
        private List<Object> array() {
            List<Object> list = new ArrayList<>(); i++; skip();
            if (peek() == ']') { i++; return list; }
            while (true) {
                list.add(value()); skip();
                char c = peek(); i++;
                if (c == ']') return list;
                if (c != ',') throw new IllegalArgumentException("Esperado ',' ou ']' em array JSON");
            }
        }
        private String string() {
            if (peek() != '"') throw new IllegalArgumentException("Esperada string JSON na posicao " + i);
            i++; StringBuilder b = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return b.toString();
                if (c == '\\' && i < s.length()) {
                    char e = s.charAt(i++);
                    switch (e) {
                        case '"' -> b.append('"');
                        case '\\' -> b.append('\\');
                        case '/' -> b.append('/');
                        case 'n' -> b.append('\n');
                        case 'r' -> b.append('\r');
                        case 't' -> b.append('\t');
                        case 'b' -> b.append('\b');
                        case 'f' -> b.append('\f');
                        case 'u' -> { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; }
                        default -> throw new IllegalArgumentException("Escape JSON invalido: \\" + e);
                    }
                } else b.append(c);
            }
            throw new IllegalArgumentException("String JSON nao fechada");
        }
        private Number number() {
            int start = i;
            while (i < s.length() && "-+0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (start == i) throw new IllegalArgumentException("JSON invalido na posicao " + i);
            String n = s.substring(start, i);
            try { return n.contains(".") || n.contains("e") || n.contains("E") ? Double.parseDouble(n) : Long.parseLong(n); }
            catch (NumberFormatException e) { throw new IllegalArgumentException("Numero JSON invalido: " + n); }
        }
    }
}
