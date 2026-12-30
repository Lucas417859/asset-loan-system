package br.com.lucasvieira.assetloan.repository;

import br.com.lucasvieira.assetloan.domain.Models.*;
import java.util.List;
import java.util.Optional;

/** Contrato de persistencia. Implementacao real: JDBC/PostgreSQL; testes usam um fake em memoria. */
public interface AssetLoanRepository {
    Asset saveAsset(Asset a);
    Asset updateAsset(Asset a);
    Optional<Asset> findAsset(long id);
    Optional<Asset> findAssetByCode(String code);
    List<Asset> listAssets();

    /**
     * Registra o emprestimo E marca o equipamento como LOANED.
     * Na implementacao JDBC as duas escritas vao na mesma transacao,
     * para nunca existir emprestimo ativo com equipamento "disponivel".
     */
    Loan createLoanAndMarkAsset(Loan loan, Asset asset);
    /** Registra a devolucao E libera o equipamento (mesma transacao no JDBC). */
    Loan returnLoanAndReleaseAsset(Loan loan, Asset asset);
    Optional<Loan> findLoan(long id);
    List<Loan> listLoans();
    List<Loan> listLoansByAsset(long assetId);
    Optional<Loan> findActiveLoanByAsset(long assetId);
}
