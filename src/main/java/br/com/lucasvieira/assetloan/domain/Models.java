package br.com.lucasvieira.assetloan.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Modelos de dominio (records imutaveis, Java 17). */
public final class Models {
    private Models() {}

    public enum AssetStatus { AVAILABLE, LOANED, MAINTENANCE, RETIRED }

    public record Asset(Long id, String code, String name, String category,
                        String serialNumber, String location, AssetStatus status) {
        public Asset withStatus(AssetStatus newStatus) {
            return new Asset(id, code, name, category, serialNumber, location, newStatus);
        }
    }

    public enum LoanStatus { ACTIVE, RETURNED, RETURNED_LATE }

    public record Loan(Long id, Long assetId, String borrowerName, String borrowerEmail,
                       LocalDate loanedAt, LocalDate dueDate, LocalDate returnedAt,
                       LoanStatus status, String notes, String returnNotes) {
        /** Atraso e derivado da data: emprestimo ativo cujo prazo ja passou. */
        public boolean isOverdueOn(LocalDate today) {
            return status == LoanStatus.ACTIVE && dueDate.isBefore(today);
        }
        /** Dias de atraso (ativo vencido ou devolvido com atraso); 0 se em dia. */
        public long daysLateOn(LocalDate today) {
            LocalDate reference = status == LoanStatus.ACTIVE ? today : returnedAt;
            if (reference == null) return 0;
            return Math.max(0, ChronoUnit.DAYS.between(dueDate, reference));
        }
    }
}
