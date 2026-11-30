CREATE TABLE rejected_request (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    request_ref VARCHAR(36) NOT NULL UNIQUE,
    transaction_id VARCHAR(100),
    type VARCHAR(100),
    channel VARCHAR(100),
    source_account VARCHAR(100),
    destination_account VARCHAR(100),
    amount VARCHAR(100),
    error_category VARCHAR(30) NOT NULL,
    reason VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_rejected_request_category CHECK (error_category IN ('VALIDATION','ACCOUNT_NOT_FOUND','ACCOUNT_NOT_ACTIVE','INSUFFICIENT_BALANCE','SYSTEM_ERROR'))
);