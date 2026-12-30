-- asset-loan-system: equipamentos e emprestimos (PostgreSQL 16)
CREATE TABLE IF NOT EXISTS assets (
    id            BIGSERIAL PRIMARY KEY,
    code          VARCHAR(40) NOT NULL UNIQUE CHECK (btrim(code) <> ''),
    name          VARCHAR(140) NOT NULL CHECK (btrim(name) <> ''),
    category      VARCHAR(80),
    serial_number VARCHAR(80),
    location      VARCHAR(120),
    status        VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE'
                  CHECK (status IN ('AVAILABLE','LOANED','MAINTENANCE','RETIRED')),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS loans (
    id             BIGSERIAL PRIMARY KEY,
    asset_id       BIGINT NOT NULL REFERENCES assets(id),
    borrower_name  VARCHAR(120) NOT NULL CHECK (btrim(borrower_name) <> ''),
    borrower_email VARCHAR(160),
    loaned_at      DATE NOT NULL DEFAULT CURRENT_DATE,
    due_date       DATE NOT NULL,
    returned_at    DATE,
    status         VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                   CHECK (status IN ('ACTIVE','RETURNED','RETURNED_LATE')),
    notes          TEXT,
    return_notes   TEXT,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (due_date >= loaned_at),
    CHECK (returned_at IS NULL OR returned_at >= loaned_at),
    CHECK (status = 'ACTIVE' OR returned_at IS NOT NULL),
    CHECK (status <> 'RETURNED_LATE' OR returned_at > due_date)
);

-- Garantia no banco: um equipamento nunca tem dois emprestimos ativos ao mesmo tempo,
-- mesmo se duas requisicoes chegarem juntas (a regra tambem existe no servico).
CREATE UNIQUE INDEX IF NOT EXISTS uq_active_loan_per_asset
    ON loans (asset_id) WHERE status = 'ACTIVE';
CREATE INDEX IF NOT EXISTS idx_loans_due_active ON loans (due_date) WHERE status = 'ACTIVE';
CREATE INDEX IF NOT EXISTS idx_assets_status ON assets (status);
