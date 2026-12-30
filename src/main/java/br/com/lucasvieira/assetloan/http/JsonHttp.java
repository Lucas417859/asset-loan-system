package br.com.lucasvieira.assetloan.http;

import com.sun.net.httpserver.HttpExchange;
import br.com.lucasvieira.assetloan.util.Json;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Utilidades HTTP/JSON compartilhadas pelos handlers (sem framework). */
public final class JsonHttp {
    private JsonHttp() {}

    public static String readBody(HttpExchange ex) throws IOException {
        return new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }
    public static void send(HttpExchange ex, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) { out.write(bytes); }
    }
    /** Formato unico de erro da API: {"error":"mensagem","status":400} */
    public static void error(HttpExchange ex, int status, String message) throws IOException {
        send(ex, status, "{\"error\":" + Json.quote(message) + ",\"status\":" + status + "}");
    }
    public static Map<String, String> query(HttpExchange ex) {
        Map<String, String> q = new LinkedHashMap<>();
        String raw = ex.getRequestURI().getRawQuery();
        if (raw == null || raw.isBlank()) return q;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) q.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                              URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
        }
        return q;
    }
    /** Segmentos do caminho sem vazios: /employees/3 -> ["employees","3"] */
    public static String[] segments(HttpExchange ex) {
        String path = ex.getRequestURI().getPath();
        return java.util.Arrays.stream(path.split("/")).filter(s -> !s.isBlank()).toArray(String[]::new);
    }
    public static long parseId(String s) {
        try { return Long.parseLong(s); }
        catch (NumberFormatException e) { throw new IllegalArgumentException("Id invalido: " + s); }
    }
}
