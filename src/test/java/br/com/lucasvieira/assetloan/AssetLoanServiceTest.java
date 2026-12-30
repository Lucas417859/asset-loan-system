package br.com.lucasvieira.assetloan;

import br.com.lucasvieira.assetloan.domain.BusinessException;
import br.com.lucasvieira.assetloan.domain.Models.*;
import br.com.lucasvieira.assetloan.service.AssetLoanService;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Testes das regras de negocio com runner proprio (sem JUnit, para rodar so com javac/java).
 * O relogio e controlado pelo teste para simular atraso.
 */
public class AssetLoanServiceTest {
    private static int passed = 0, failed = 0;
    public static void main(String[] args) {
        AtomicReference<LocalDate> clock = new AtomicReference<>(LocalDate.of(2026, 1, 10));
        AssetLoanService svc = new AssetLoanService(new FakeAssetLoanRepository(), clock::get);

        Asset notebook = svc.createAsset("NB-001", "Notebook ficticio", "Informatica", "SN-1", "Sala");
        check(notebook.status() == AssetStatus.AVAILABLE, "equipamento nasce AVAILABLE");
        expectError(() -> svc.createAsset("nb-001", "Outro", null, null, null), 409, "codigo duplicado (sem diferenciar caixa) gera conflito");
        expectError(() -> svc.createAsset("", "Sem codigo", null, null, null), 400, "codigo vazio gera 400");

        Loan loan = svc.loan(notebook.id(), "Pessoa Exemplo", "p@empresa-ficticia.com", null,
                             LocalDate.of(2026, 1, 17), null);
        check(loan.status() == LoanStatus.ACTIVE, "emprestimo nasce ACTIVE");
        check(svc.getAsset(notebook.id()).status() == AssetStatus.LOANED, "emprestimo marca equipamento como LOANED");
        check(svc.listAvailable().isEmpty(), "equipamento emprestado sai da lista de disponiveis");
        expectError(() -> svc.loan(notebook.id(), "Outra Pessoa", null, null, LocalDate.of(2026, 1, 20), null),
                    409, "equipamento emprestado NAO pode ser emprestado de novo");
        expectError(() -> svc.sendToMaintenance(notebook.id()), 409, "equipamento emprestado nao vai para manutencao");
        expectError(() -> svc.loan(9999L, "X", null, null, LocalDate.of(2026, 1, 20), null), 404, "equipamento inexistente gera 404");

        check(svc.listOverdue().isEmpty(), "sem atraso antes do prazo");
        clock.set(LocalDate.of(2026, 1, 20));
        check(svc.listOverdue().size() == 1, "aparece como atrasado apos o prazo");
        check(svc.getLoan(loan.id()).daysLateOn(clock.get()) == 3, "dias de atraso calculados (3)");

        Loan returned = svc.returnLoan(loan.id(), null, "Devolvido com 3 dias de atraso");
        check(returned.status() == LoanStatus.RETURNED_LATE, "devolucao apos o prazo marca RETURNED_LATE");
        check(svc.getAsset(notebook.id()).status() == AssetStatus.AVAILABLE, "devolucao libera o equipamento");
        check(svc.listOverdue().isEmpty(), "devolvido sai da lista de atrasados");
        expectError(() -> svc.returnLoan(loan.id(), null, null), 409, "devolver duas vezes e bloqueado");

        Loan loan2 = svc.loan(notebook.id(), "Pessoa Exemplo", null, null, LocalDate.of(2026, 1, 25), null);
        Loan onTime = svc.returnLoan(loan2.id(), LocalDate.of(2026, 1, 25), null);
        check(onTime.status() == LoanStatus.RETURNED, "devolucao no dia do prazo e RETURNED (sem atraso)");
        check(onTime.daysLateOn(clock.get()) == 0, "sem dias de atraso na devolucao em dia");

        expectError(() -> svc.loan(notebook.id(), "X", null, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 31), null),
                    400, "prazo anterior ao emprestimo gera 400");
        expectError(() -> svc.loan(notebook.id(), " ", null, null, LocalDate.of(2026, 2, 1), null),
                    400, "borrowerName vazio gera 400");

        svc.sendToMaintenance(notebook.id());
        check(svc.getAsset(notebook.id()).status() == AssetStatus.MAINTENANCE, "disponivel pode ir para manutencao");
        expectError(() -> svc.loan(notebook.id(), "X", null, null, LocalDate.of(2026, 2, 1), null),
                    409, "equipamento em manutencao nao pode ser emprestado");
        svc.returnFromMaintenance(notebook.id());
        check(svc.getAsset(notebook.id()).status() == AssetStatus.AVAILABLE, "volta da manutencao para AVAILABLE");

        System.out.printf("%nResultado: %d passaram, %d falharam%n", passed, failed);
        if (failed > 0) System.exit(1);
    }
    private static void check(boolean cond, String name) {
        if (cond) { passed++; System.out.println("PASS - " + name); }
        else { failed++; System.out.println("FAIL - " + name); }
    }
    private static void expectError(Runnable r, int status, String name) {
        try { r.run(); check(false, name + " (nenhum erro lancado)"); }
        catch (BusinessException e) { check(e.status() == status, name + " (status " + e.status() + ")"); }
    }
}
