# Entity relationship diagram

Eight physical tables as defined in migrations v1, v3 and v5.

```mermaid

erDiagram
    BRANCH ||--o{ ACCOUNT : "has"
    CUSTOMER ||--o{ ACCOUNT : "owns"
    CUSTOMER |o--o| APP_USER : "customer login"
    BRANCH |o--o{ APP_USER : "manager login"
    BANK_TRANSACTION ||--o{ TRANSACTION_AUDIT : "audited by"
    BANK_TRANSACTION ||--o| FAILED_TRANSACTION : "may have"

    BRANCH {
        bigint branch_id PK
        varchar name
        varchar ifsc_code UK
        varchar address
        varchar city
        varchar state
        varchar postal_code
    }

    CUSTOMER {
        bigint customer_id PK
        varchar first_name
        varchar last_name
        varchar email UK
        varchar phone_number
        date date_of_birth
        varchar address
        timestamp created_at
    }

    ACCOUNT {
        bigint account_id PK
        bigint customer_id FK
        bigint branch_id FK
        varchar account_number UK
        decimal balance
        varchar status
        timestamp created_at
    }
    
    BANK_TRANSACTION {
        bigint id PK
        varchar transaction_id UK
        varchar type
        varchar channel
        varchar source_account
        varchar destination_account
        decimal amount
        varchar status
        timestamp created_at
    }

    TRANSACTION_AUDIT {
        bigint id PK
        varchar transaction_id FK
        varchar outcome
        varchar thread_name
        bigint duration_ms
        timestamp created_at
    }

    FAILED_TRANSACTION {
        bigint id PK
        varchar transaction_id FK, UK
        varchar error_category
        varchar reason
        timestamp created_at
    }
    REJECTED_REQUEST {
        bigint id PK
        varchar request_ref UK
        varchar transaction_id
        varchar type
        varchar channel
        varchar source_account
        varchar destination_account
        varchar amount
        varchar error_category
        varchar reason
        timestamp created_at
    }

    APP_USER {
        bigint user_id PK
        varchar username UK
        varchar password_hash
        varchar role
        bigint customer_id FK, UK
        bigint branch_id FK
        boolean must_change_password
        timestamp created_at
    }

```

`APP_USER.customer_id` and `APP_USER.branch_id` are nullable and constrained by role: an administrator has neither, a branch manager has a branch only, and a customer login has a customer only. A customer has at most one login. Transaction source/destination account numbers are logical references, not database foreign keys, so invalid account numbers may be retained in rejected booked transactions. `REJECTED_REQUEST` has no FK to the booked transaction table; a malformed request may not have a valid booked ID.

**Constraints**
- chk_account_balance: `balance >= 0`
- chk_account_status: `status is one of ACTIVE, INACTIVE, FROZEN, CLOSED`
- fk_account_customer: `account.customer_id references customer(customer_id)`
- fk_account_branch: `account.branch_id references branch(branch_id)`
- chk_transaction_type: `type is one of DEPOSIT, WITHDRAWAL, TRANSFER`
- chk_transaction_channel: `channel is one of ATM, INTERNET, BRANCH, MOBILE, UPI`
- chk_transaction_status: `status is one of SUCCESS, REJECTED, FAILED`
- chk_audit_outcome: `outcome is one of SUCCESS, REJECTED, FAILED, DUPLICATE`
- chk_audit_duration: `duration_ms >= 0`
- chk_error_category: `category is one of VALIDATION, ACCOUNT_NOT_FOUND, ACCOUNT_NOT_ACTIVE, INSUFFICIENT_BALANCE, SYSTEM_ERROR`
- fk_audit_transaction: `transaction_audit.transaction_id references bank_transaction(transaction_id)`
- fk_failed_transaction: `failed_transaction.transaction_id references bank_transaction(transaction_id)`
- chk_app_user_role: `role is one of ADMIN, BRANCH_MANAGER, CUSTOMER`
- chk_app_user_scope: role-specific customer/branch nullability
- chk_rejected_request_category: same persisted error categories as failed_transaction
- UNIQUE: `app_user.username, app_user.customer_id, rejected_request.request_ref` and `branch.ifsc_code, customer.email, account.account_number, bank_transaction.transaction_id, failed_transaction.transaction_id`
- Defaults: `balance is 0.00, status is ACTIVE, and created_at is CURRENT_TIMESTAMP`

Reporting indexes (v4): `(source_account, created_at)`, `(destination_account, created_at)`, `(created_at, status, type, amount)`. See [query analysis](query-analysis.md).
