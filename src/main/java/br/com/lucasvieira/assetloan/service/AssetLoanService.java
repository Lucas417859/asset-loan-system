package br.com.lucasvieira.assetloan.service;

import br.com.lucasvieira.assetloan.domain.BusinessException;
import br.com.lucasvieira.assetloan.domain.Models.*;
import br.com.lucasvieira.assetloan.repository.AssetLoanRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;

/**
 * Regras de negocio de emprestimo de equipamentos.
 * A data "de hoje" vem de um Supplier para os testes poderem fixar uma data
 * e simular atraso sem esperar dias reais.
 */
public class AssetLoanService {
    private final AssetLoanRepository repo;
    private final Supplier<LocalDate> today;
    public AssetLoanService(AssetLoanRepository repo, Supplier<LocalDate> today) { this.repo = repo; this.today = today; }
    public LocalDate today() { return today.get(); }

    public Asset createAsset(String code, String name, String category, String serialNumber, String location) {
        requireText(code, "code"); requireText(name, "name");
        if (repo.findAssetByCode(code.trim()).isPresent())
            throw BusinessException.conflict("Ja existe equipamento com o codigo " + code.trim());
        return repo.saveAsset(new Asset(null, code.trim().toUpperCase(), name.trim(),
                                        trimOrNull(category), trimOrNull(serialNumber), trimOrNull(location),
                                        AssetStatus.AVAILABLE));
    }
    public Asset getAsset(long id) {
        return repo.findAsset(id).orElseThrow(() -> BusinessException.notFound("Equipamento " + id + " nao encontrado"));
    }
    public List<Asset> listAssets(String status) {
        List<Asset> all = repo.listAssets();
        if (status == null || status.isBlank()) return all;
        AssetStatus parsed = parseEnum(status, AssetStatus.class, "status");
        return all.stream().filter(a -> a.status() == parsed).toList();
    }
    public List<Asset> listAvailable() { return listAssets(AssetStatus.AVAILABLE.name()); }

    /** Manutencao so faz sentido para equipamento disponivel (nao emprestado). */
    public Asset sendToMaintenance(long assetId) {
        Asset a = getAsset(assetId);
        if (a.status() != AssetStatus.AVAILABLE)
            throw BusinessException.conflict("Somente equipamento AVAILABLE pode ir para manutencao (atual: " + a.status() + ")");
        return repo.updateAsset(a.withStatus(AssetStatus.MAINTENANCE));
    }
    public Asset returnFromMaintenance(long assetId) {
        Asset a = getAsset(assetId);
        if (a.status() != AssetStatus.MAINTENANCE)
            throw BusinessException.conflict("Equipamento nao esta em manutencao (atual: " + a.status() + ")");
        return repo.updateAsset(a.withStatus(AssetStatus.AVAILABLE));
    }

    /**
     * Empresta um equipamento. Regra central: so equipamento AVAILABLE pode ser
     * emprestado - emprestado, em manutencao ou aposentado gera conflito (409).
     * O prazo (dueDate) e obrigatorio e nao pode ser anterior a data do emprestimo.
     */
    public Loan loan(Long assetId, String borrowerName, String borrowerEmail,
                     LocalDate loanedAt, LocalDate dueDate, String notes) {
        if (assetId == null) throw BusinessException.badRequest("assetId e obrigatorio");
        requireText(borrowerName, "borrowerName");
        if (borrowerEmail != null && !borrowerEmail.isBlank() && !borrowerEmail.contains("@"))
            throw BusinessException.badRequest("borrowerEmail invalido: " + borrowerEmail);
        if (dueDate == null) throw BusinessException.badRequest("dueDate (prazo de devolucao) e obrigatorio");
        LocalDate start = loanedAt == null ? today.get() : loanedAt;
        if (dueDate.isBefore(start)) throw BusinessException.badRequest("dueDate nao pode ser anterior a data do emprestimo");

        Asset asset = getAsset(assetId);
        if (asset.status() != AssetStatus.AVAILABLE)
            throw BusinessException.conflict("Equipamento nao esta disponivel para emprestimo (status atual: " + asset.status() + ")");
        // Defesa extra alem do status: nunca dois emprestimos ativos para o mesmo equipamento.
        if (repo.findActiveLoanByAsset(assetId).isPresent())
            throw BusinessException.conflict("Equipamento ja possui um emprestimo ativo");

        Loan loan = new Loan(null, assetId, borrowerName.trim(), trimOrNull(borrowerEmail),
                             start, dueDate, null, LoanStatus.ACTIVE, trimOrNull(notes), null);
        return repo.createLoanAndMarkAsset(loan, asset.withStatus(AssetStatus.LOANED));
    }

    /**
     * Devolucao: libera o equipamento (volta a AVAILABLE) e marca RETURNED_LATE
     * se a data de devolucao passou do prazo; caso contrario, RETURNED.
     */
    public Loan returnLoan(long loanId, LocalDate returnedAt, String returnNotes) {
        Loan loan = getLoan(loanId);
        if (loan.status() != LoanStatus.ACTIVE)
            throw BusinessException.conflict("Emprestimo ja foi devolvido (status atual: " + loan.status() + ")");
        LocalDate back = returnedAt == null ? today.get() : returnedAt;
        if (back.isBefore(loan.loanedAt()))
            throw BusinessException.badRequest("Data de devolucao anterior a data do emprestimo");
        LoanStatus finalStatus = back.isAfter(loan.dueDate()) ? LoanStatus.RETURNED_LATE : LoanStatus.RETURNED;
        Loan updated = new Loan(loan.id(), loan.assetId(), loan.borrowerName(), loan.borrowerEmail(),
                                loan.loanedAt(), loan.dueDate(), back, finalStatus, loan.notes(), trimOrNull(returnNotes));
        Asset asset = getAsset(loan.assetId());
        return repo.returnLoanAndReleaseAsset(updated, asset.withStatus(AssetStatus.AVAILABLE));
    }

    public Loan getLoan(long id) {
        return repo.findLoan(id).orElseThrow(() -> BusinessException.notFound("Emprestimo " + id + " nao encontrado"));
    }
    public List<Loan> listLoans(String status, Long assetId) {
        List<Loan> all = assetId == null ? repo.listLoans() : repo.listLoansByAsset(assetId);
        if (status == null || status.isBlank()) return all;
        if (status.trim().equalsIgnoreCase("OVERDUE")) return listOverdue();
        LoanStatus parsed = parseEnum(status, LoanStatus.class, "status");
        return all.stream().filter(l -> l.status() == parsed).toList();
    }
    /** Emprestimos ativos cujo prazo ja passou (atrasados agora). */
    public List<Loan> listOverdue() {
        LocalDate now = today.get();
        return repo.listLoans().stream().filter(l -> l.isOverdueOn(now)).toList();
    }

    private static void requireText(String v, String field) {
        if (v == null || v.isBlank()) throw BusinessException.badRequest("Campo '" + field + "' e obrigatorio");
    }
    private static String trimOrNull(String v) { return v == null || v.isBlank() ? null : v.trim(); }
    private static <E extends Enum<E>> E parseEnum(String value, Class<E> type, String field) {
        try { return Enum.valueOf(type, value.trim().toUpperCase()); }
        catch (IllegalArgumentException e) {
            throw BusinessException.badRequest(field + " invalido: " + value
                + " (valores: " + java.util.Arrays.toString(type.getEnumConstants()) + ")");
        }
    }
}
