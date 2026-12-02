create index idx_bank_transaction_source on bank_transaction (source_account, created_at);
create index idx_bank_transaction_destination on bank_transaction (destination_account, created_at);
create index idx_bank_transaction_day on bank_transaction (created_at, status, type, amount);