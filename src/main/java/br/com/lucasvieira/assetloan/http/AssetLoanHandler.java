package br.com.lucasvieira.assetloan.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import br.com.lucasvieira.assetloan.domain.BusinessException;
import br.com.lucasvieira.assetloan.domain.Models.*;
import br.com.lucasvieira.assetloan.service.AssetLoanService;
import br.com.lucasvieira.assetloan.util.Json;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Roteamento HTTP manual sobre com.sun.net.httpserver (sem framework web). */
public class AssetLoanHandler implements HttpHandler {
    private final AssetLoanService service;
    public AssetLoanHandler(AssetLoanService service) { this.service = service; }

    @Override public void handle(HttpExchange ex) throws IOException {
        try { route(ex); }
        catch (BusinessException e) { JsonHttp.error(ex, e.status(), e.getMessage()); }
        catch (IllegalArgumentException e) { JsonHttp.error(ex, 400, e.getMessage()); }
        catch (Exception e) {
            System.err.println("Erro interno: " + e);
            JsonHttp.error(ex, 500, "Erro interno do servidor");
        }
    }

    private void route(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod();
        String[] seg = JsonHttp.segments(ex);
        Map<String, String> q = JsonHttp.query(ex);

        if (seg.length == 1 && seg[0].equals("health") && method.equals("GET")) {
            JsonHttp.send(ex, 200, "{\"status\":\"ok\",\"service\":\"asset-loan-system\"}"); return;
        }
        if (seg.length >= 1 && seg[0].equals("assets")) {
            if (seg.length == 2 && seg[1].equals("available") && method.equals("GET")) {
                JsonHttp.send(ex, 200, array(service.listAvailable(), AssetLoanHandler::assetJson)); return;
            }
            if (seg.length == 1 && method.equals("POST")) {
                Map<String, Object> b = body(ex);
                Asset a = service.createAsset(Json.getString(b, "code"), Json.getString(b, "name"),
                                              Json.getString(b, "category"), Json.getString(b, "serialNumber"),
                                              Json.getString(b, "location"));
                JsonHttp.send(ex, 201, assetJson(a)); return;
            }
            if (seg.length == 1 && method.equals("GET")) {
                JsonHttp.send(ex, 200, array(service.listAssets(q.get("status")), AssetLoanHandler::assetJson)); return;
            }
            if (seg.length == 2 && method.equals("GET")) {
                JsonHttp.send(ex, 200, assetJson(service.getAsset(JsonHttp.parseId(seg[1])))); return;
            }
            if (seg.length == 3 && seg[2].equals("maintenance") && method.equals("POST")) {
                JsonHttp.send(ex, 200, assetJson(service.sendToMaintenance(JsonHttp.parseId(seg[1])))); return;
            }
            if (seg.length == 3 && seg[2].equals("available") && method.equals("POST")) {
                JsonHttp.send(ex, 200, assetJson(service.returnFromMaintenance(JsonHttp.parseId(seg[1])))); return;
            }
        }
        if (seg.length >= 1 && seg[0].equals("loans")) {
            if (seg.length == 2 && seg[1].equals("overdue") && method.equals("GET")) {
                JsonHttp.send(ex, 200, array(service.listOverdue(), this::loanJson)); return;
            }
            if (seg.length == 1 && method.equals("POST")) {
                Map<String, Object> b = body(ex);
                Loan l = service.loan(Json.getLong(b, "assetId"), Json.getString(b, "borrowerName"),
                                      Json.getString(b, "borrowerEmail"), parseDate(Json.getString(b, "loanedAt")),
                                      parseDate(Json.getString(b, "dueDate")), Json.getString(b, "notes"));
                JsonHttp.send(ex, 201, loanJson(l)); return;
            }
            if (seg.length == 1 && method.equals("GET")) {
                Long assetId = q.containsKey("assetId") ? JsonHttp.parseId(q.get("assetId")) : null;
                JsonHttp.send(ex, 200, array(service.listLoans(q.get("status"), assetId), this::loanJson)); return;
            }
            if (seg.length == 2 && method.equals("GET")) {
                JsonHttp.send(ex, 200, loanJson(service.getLoan(JsonHttp.parseId(seg[1])))); return;
            }
            if (seg.length == 3 && seg[2].equals("return") && method.equals("POST")) {
                Map<String, Object> b = body(ex);
                Loan l = service.returnLoan(JsonHttp.parseId(seg[1]), parseDate(Json.getString(b, "returnedAt")),
                                            Json.getString(b, "returnNotes"));
                JsonHttp.send(ex, 200, loanJson(l)); return;
            }
        }
        JsonHttp.error(ex, 404, "Rota nao encontrada: " + method + " " + ex.getRequestURI().getPath());
    }

    private Map<String, Object> body(HttpExchange ex) throws IOException { return Json.parseObject(JsonHttp.readBody(ex)); }
    private LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try { return LocalDate.parse(s); } catch (DateTimeParseException e) { throw new IllegalArgumentException("Data invalida (use AAAA-MM-DD): " + s); }
    }
    private <T> String array(List<T> items, java.util.function.Function<T, String> f) {
        return items.stream().map(f).collect(Collectors.joining(",", "[", "]"));
    }
    static String assetJson(Asset a) {
        return "{\"id\":" + a.id() + ",\"code\":" + Json.quote(a.code()) + ",\"name\":" + Json.quote(a.name())
             + ",\"category\":" + Json.quote(a.category()) + ",\"serialNumber\":" + Json.quote(a.serialNumber())
             + ",\"location\":" + Json.quote(a.location()) + ",\"status\":" + Json.quote(a.status().name()) + "}";
    }
    String loanJson(Loan l) {
        LocalDate today = service.today();
        return "{\"id\":" + l.id() + ",\"assetId\":" + l.assetId()
             + ",\"borrowerName\":" + Json.quote(l.borrowerName()) + ",\"borrowerEmail\":" + Json.quote(l.borrowerEmail())
             + ",\"loanedAt\":" + Json.quote(str(l.loanedAt())) + ",\"dueDate\":" + Json.quote(str(l.dueDate()))
             + ",\"returnedAt\":" + Json.quote(str(l.returnedAt())) + ",\"status\":" + Json.quote(l.status().name())
             + ",\"overdue\":" + l.isOverdueOn(today) + ",\"daysLate\":" + l.daysLateOn(today)
             + ",\"notes\":" + Json.quote(l.notes()) + ",\"returnNotes\":" + Json.quote(l.returnNotes()) + "}";
    }
    private static String str(LocalDate d) { return d == null ? null : d.toString(); }
}
