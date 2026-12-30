package br.com.lucasvieira.assetloan;

import br.com.lucasvieira.assetloan.domain.Models.*;
import br.com.lucasvieira.assetloan.repository.AssetLoanRepository;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

/** Fake em memoria para testes: nao depende de PostgreSQL. */
public class FakeAssetLoanRepository implements AssetLoanRepository {
    private final AtomicLong seq = new AtomicLong(1);
    private final Map<Long, Asset> assets = new LinkedHashMap<>();
    private final Map<Long, Loan> loans = new LinkedHashMap<>();

    public Asset saveAsset(Asset a) {
        Asset saved = new Asset(seq.getAndIncrement(), a.code(), a.name(), a.category(),
                                a.serialNumber(), a.location(), a.status());
        assets.put(saved.id(), saved); return saved;
    }
    public Asset updateAsset(Asset a) { assets.put(a.id(), a); return a; }
    public Optional<Asset> findAsset(long id) { return Optional.ofNullable(assets.get(id)); }
    public Optional<Asset> findAssetByCode(String code) {
        return assets.values().stream().filter(a -> a.code().equalsIgnoreCase(code)).findFirst();
    }
    public List<Asset> listAssets() { return List.copyOf(assets.values()); }

    public Loan createLoanAndMarkAsset(Loan loan, Asset asset) {
        Loan saved = new Loan(seq.getAndIncrement(), loan.assetId(), loan.borrowerName(), loan.borrowerEmail(),
                              loan.loanedAt(), loan.dueDate(), null, loan.status(), loan.notes(), null);
        loans.put(saved.id(), saved); assets.put(asset.id(), asset); return saved;
    }
    public Loan returnLoanAndReleaseAsset(Loan loan, Asset asset) {
        loans.put(loan.id(), loan); assets.put(asset.id(), asset); return loan;
    }
    public Optional<Loan> findLoan(long id) { return Optional.ofNullable(loans.get(id)); }
    public List<Loan> listLoans() { return List.copyOf(loans.values()); }
    public List<Loan> listLoansByAsset(long assetId) {
        return loans.values().stream().filter(l -> l.assetId() == assetId).toList();
    }
    public Optional<Loan> findActiveLoanByAsset(long assetId) {
        return loans.values().stream()
            .filter(l -> l.assetId() == assetId && l.status() == LoanStatus.ACTIVE).findFirst();
    }
}
