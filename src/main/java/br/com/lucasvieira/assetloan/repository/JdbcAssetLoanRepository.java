package br.com.lucasvieira.assetloan.repository;

import br.com.lucasvieira.assetloan.domain.Models.*;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Implementacao JDBC pura (sem ORM), com transacao nas operacoes de emprestimo/devolucao. */
public class JdbcAssetLoanRepository implements AssetLoanRepository {
    private final String url, user, password;
    public JdbcAssetLoanRepository(String url, String user, String password) {
        this.url = url; this.user = user; this.password = password;
    }
    private Connection open() throws SQLException { return DriverManager.getConnection(url, user, password); }
    private static RuntimeException wrap(SQLException e) { return new RuntimeException("Erro de banco de dados: " + e.getMessage(), e); }
    private static LocalDate date(ResultSet rs, String col) throws SQLException {
        Date d = rs.getDate(col); return d == null ? null : d.toLocalDate();
    }

    @Override public Asset saveAsset(Asset a) {
        String sql = "INSERT INTO assets(code,name,category,serial_number,location,status) VALUES (?,?,?,?,?,?) RETURNING id";
        try (Connection c = open(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, a.code()); ps.setString(2, a.name()); ps.setString(3, a.category());
            ps.setString(4, a.serialNumber()); ps.setString(5, a.location()); ps.setString(6, a.status().name());
            try (ResultSet rs = ps.executeQuery()) { rs.next();
                return new Asset(rs.getLong(1), a.code(), a.name(), a.category(), a.serialNumber(), a.location(), a.status()); }
        } catch (SQLException ex) { throw wrap(ex); }
    }
    @Override public Asset updateAsset(Asset a) {
        try (Connection c = open()) { updateAsset(c, a); return a; }
        catch (SQLException ex) { throw wrap(ex); }
    }
    private void updateAsset(Connection c, Asset a) throws SQLException {
        String sql = "UPDATE assets SET code=?,name=?,category=?,serial_number=?,location=?,status=? WHERE id=?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, a.code()); ps.setString(2, a.name()); ps.setString(3, a.category());
            ps.setString(4, a.serialNumber()); ps.setString(5, a.location()); ps.setString(6, a.status().name());
            ps.setLong(7, a.id()); ps.executeUpdate();
        }
    }
    private Asset mapAsset(ResultSet rs) throws SQLException {
        return new Asset(rs.getLong("id"), rs.getString("code"), rs.getString("name"), rs.getString("category"),
                         rs.getString("serial_number"), rs.getString("location"), AssetStatus.valueOf(rs.getString("status")));
    }
    @Override public Optional<Asset> findAsset(long id) { return queryOne("SELECT * FROM assets WHERE id=?", id, this::mapAsset); }
    @Override public Optional<Asset> findAssetByCode(String code) {
        try (Connection c = open(); PreparedStatement ps = c.prepareStatement("SELECT * FROM assets WHERE upper(code)=upper(?)")) {
            ps.setString(1, code);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? Optional.of(mapAsset(rs)) : Optional.empty(); }
        } catch (SQLException ex) { throw wrap(ex); }
    }
    @Override public List<Asset> listAssets() { return queryList("SELECT * FROM assets ORDER BY id", this::mapAsset); }

    @Override public Loan createLoanAndMarkAsset(Loan loan, Asset asset) {
        String sql = "INSERT INTO loans(asset_id,borrower_name,borrower_email,loaned_at,due_date,status,notes) "
                   + "VALUES (?,?,?,?,?,?,?) RETURNING id";
        try (Connection c = open()) {
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setLong(1, loan.assetId()); ps.setString(2, loan.borrowerName()); ps.setString(3, loan.borrowerEmail());
                ps.setDate(4, Date.valueOf(loan.loanedAt())); ps.setDate(5, Date.valueOf(loan.dueDate()));
                ps.setString(6, loan.status().name()); ps.setString(7, loan.notes());
                long id;
                try (ResultSet rs = ps.executeQuery()) { rs.next(); id = rs.getLong(1); }
                updateAsset(c, asset);
                c.commit();
                return new Loan(id, loan.assetId(), loan.borrowerName(), loan.borrowerEmail(), loan.loanedAt(),
                                loan.dueDate(), null, loan.status(), loan.notes(), null);
            } catch (SQLException ex) { c.rollback(); throw ex; }
            finally { c.setAutoCommit(true); }
        } catch (SQLException ex) { throw wrap(ex); }
    }

    @Override public Loan returnLoanAndReleaseAsset(Loan loan, Asset asset) {
        String sql = "UPDATE loans SET returned_at=?,status=?,return_notes=? WHERE id=?";
        try (Connection c = open()) {
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setDate(1, Date.valueOf(loan.returnedAt())); ps.setString(2, loan.status().name());
                ps.setString(3, loan.returnNotes()); ps.setLong(4, loan.id()); ps.executeUpdate();
                updateAsset(c, asset);
                c.commit(); return loan;
            } catch (SQLException ex) { c.rollback(); throw ex; }
            finally { c.setAutoCommit(true); }
        } catch (SQLException ex) { throw wrap(ex); }
    }

    private Loan mapLoan(ResultSet rs) throws SQLException {
        return new Loan(rs.getLong("id"), rs.getLong("asset_id"), rs.getString("borrower_name"),
                        rs.getString("borrower_email"), date(rs, "loaned_at"), date(rs, "due_date"),
                        date(rs, "returned_at"), LoanStatus.valueOf(rs.getString("status")),
                        rs.getString("notes"), rs.getString("return_notes"));
    }
    @Override public Optional<Loan> findLoan(long id) { return queryOne("SELECT * FROM loans WHERE id=?", id, this::mapLoan); }
    @Override public List<Loan> listLoans() { return queryList("SELECT * FROM loans ORDER BY id", this::mapLoan); }
    @Override public List<Loan> listLoansByAsset(long assetId) {
        try (Connection c = open(); PreparedStatement ps = c.prepareStatement("SELECT * FROM loans WHERE asset_id=? ORDER BY id")) {
            ps.setLong(1, assetId); List<Loan> out = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) out.add(mapLoan(rs)); }
            return out;
        } catch (SQLException ex) { throw wrap(ex); }
    }
    @Override public Optional<Loan> findActiveLoanByAsset(long assetId) {
        try (Connection c = open();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM loans WHERE asset_id=? AND status='ACTIVE'")) {
            ps.setLong(1, assetId);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? Optional.of(mapLoan(rs)) : Optional.empty(); }
        } catch (SQLException ex) { throw wrap(ex); }
    }

    private interface RowMapper<T> { T map(ResultSet rs) throws SQLException; }
    private <T> Optional<T> queryOne(String sql, long id, RowMapper<T> m) {
        try (Connection c = open(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? Optional.of(m.map(rs)) : Optional.empty(); }
        } catch (SQLException ex) { throw wrap(ex); }
    }
    private <T> List<T> queryList(String sql, RowMapper<T> m) {
        try (Connection c = open(); PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            List<T> out = new ArrayList<>(); while (rs.next()) out.add(m.map(rs)); return out;
        } catch (SQLException ex) { throw wrap(ex); }
    }
}
