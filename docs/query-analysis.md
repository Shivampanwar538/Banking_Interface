# Query Performance Analysis

## Environment

- Database: MySQL 8.0.46
- Schema: `bankinginterface`
- Transaction records: 49,400 (49,200 successful)
- Benchmark accounts: 200
- Analysis: `EXPLAIN ANALYZE`

## Reporting Indexes

```sql
create index idx_bank_transaction_source on bank_transaction (source_account, created_at);

create index idx_bank_transaction_destination on bank_transaction (destination_account, created_at);

create index idx_bank_transaction_day on bank_transaction (created_at, status, type, amount);
```

## Performance Results

| Query | Without relevant indexes (ms) | With relevant indexes (ms) | Observation |
|---|---:|---:|---|
| Report 1: Top 10 accounts | 92.5 | 82.9 | Full table scans in both runs |
| Report 3: Daily amount by type | 70.0 | 86.5 | Covering index scan; no improvement |
| Report 5: Customer history (customer 1) | 195.0 | 194.0 | Full table scan in both runs |
| Report 6: Account history (BNC000001) | 33.7 | 12.2 | 63.8% faster |
| 15-day dashboard | 51.0 | 33.5 | 34.3% faster |

Reports 1 and 3 compare the date index enabled and absent. Reports 5 and 6 compare earlier runs without and with the account indexes. 

## Execution Plan Observations

| Query | Main operation | Rows and observations |
|---|---|---|
| Report 1 | Table scans and temporary aggregation | Scans 49,400 transactions twice; returns 10 accounts. |
| Report 3 | Covering index scan | Scans 49,400 index entries and returns 93 grouped rows. |
| Report 5 | Table scan and indexed failure lookup | Customer 1 owns 203 accounts and matches all 49,400 transactions. |
| Report 6 | Source and destination index range scans | Retrieves 802 outgoing and 929 incoming transactions instead of scanning 49,400 rows. |

## 15-Day Dashboard Benchmark

The query groups successful deposits and withdrawals by date and transaction type. Both variants used the same cutoff (`2026-11-17 20:26:56`, database local time), with one warm-up followed by five alternating measured runs.

| Metric | Daily index ignored | Daily index used |
|---|---:|---:|
| Entries examined | 49,400 | 24,485 |
| Matching transactions | 17,161 | 17,161 |
| Result rows | 32 | 32 |
| Median execution time | 51.0 ms | 33.5 ms |

- Index used: 33.5, 33.6, 33.1, 33.5, 33.3 ms.
- Index ignored: 51.5, 51.2, 51.0, 50.9, 50.5 ms.
- Execution time decreased by 34.3%, and entries examined decreased by 50.4%.

## Conclusion

The source and destination indexes improve individual account history, while the date-first covering index improves selective date-range reporting. 
The measured dashboard improvement applies to the 15-day test window.
