-- V1: customer table.
-- Rule: once a migration has run anywhere (a teammate's laptop, QA, prod) NEVER edit it.
-- To change the table, add a new file: V2__..., V3__...

CREATE TABLE customer (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    first_name   VARCHAR(100) NOT NULL,
    last_name    VARCHAR(100) NOT NULL,
    email        VARCHAR(255) NOT NULL,
    phone        VARCHAR(20)  NULL,
    status       VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',

    -- optimistic locking: incremented on every update; stale updates are rejected (HTTP 409)
    version      BIGINT       NOT NULL DEFAULT 0,

    -- audit columns (present on almost every table in real systems)
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,

    -- soft delete: NULL = active row; a timestamp = deleted (row kept for audit/recovery)
    deleted_at   DATETIME(6)  NULL,

    -- email must be unique among ACTIVE customers only, so a deleted customer's email can be reused.
    -- MySQL treats NULLs as distinct in a UNIQUE index, so deleted rows (NULL here) never conflict.
    email_active VARCHAR(255) GENERATED ALWAYS AS (CASE WHEN deleted_at IS NULL THEN email END) STORED,

    PRIMARY KEY (id),
    UNIQUE KEY uk_customer_email_active (email_active),
    KEY idx_customer_deleted_created (deleted_at, created_at),
    CONSTRAINT chk_customer_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
