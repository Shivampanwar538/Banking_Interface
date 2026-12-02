# Performance Analysis

## 1. Setup

- Workload: 50,000 requests per run using seed 42.
- Transaction mix: 40% deposits, 30% withdrawals and 30% transfers.
- Planned duplicates: 500; planned invalid requests: 300.
- 200 accounts, with approximately 55% of account selections targeting the first 20 accounts to create contention.
- Queue limit: 1,000.
- Connection pool size: 25.
- Logging level: WARN.
- Environment: Windows 11, 12 logical processors, Java 17.0.2, MySQL 8.0.46.

The results below are averages of four complete benchmark runs. Raw results are available in `docs/benchmark-results.md`.

## 2. Results

| Workers | Time | TPS | Speedup | Efficiency | Lock waits/request | Avg. lock wait |
|---:|---:|---:|---:|---:|---:|---:|
| 1 | 395.4 s | 126 | 1.0x | 100% | 0 | N/A |
| 5 | 102.1 s | 490 | 3.9x | 77% | 0.10 | 4.5 ms |
| 10 | 59.5 s | 840 | 6.6x | 66% | 0.19 | 6.4 ms |
| 20 | 40.2 s | 1,243 | 9.8x | 49% | 0.35 | 10.6 ms |

Every completed run produced:

- Successful: 49,200
- Rejected: 300
- Duplicate: 500
- Failed: 0

TPS includes all processed requests.

## 3. Correctness Under Load

After every completed run:

- No account had a negative balance.
- Duplicate requests were identified correctly.
- Every request received an outcome.
- Total money remained consistent.

`Final balance = Initial balance + Successful deposits - Successful withdrawals`

Two deadlocks were observed during earlier benchmark executions involving locks on the transaction ID index. A bounded retry mechanism with a maximum of three attempts was implemented to handle such conflicts.

No retries were required across the last 400,000 baseline requests.

## 4. Impact of Increasing Workers

Increasing workers from 1 to 20 improved throughput by approximately 9.8 times and reduced execution time by 89.8%.

However, efficiency decreased as more workers were added. Multiple transactions accessing the same accounts must wait for database locks.


## 5. Reduced Contention Experiment

A separate benchmark was performed with 2,000 accounts and 20 workers, keeping the other settings unchanged.

| Metric | 200 accounts | 2,000 accounts |
|---|---:|---:|
| Execution time | 40.2 s | 42.399 s |
| TPS | 1,243 | 1,179 |
| Row-lock waits | Approx. 17,300 | 2,771 |
| Average lock wait | 10.6 ms | 7.23 ms |
| Lock-wait share | 22.8% | 2.36% |
| Failed requests | 0 | 0 |

Increasing the number of accounts reduced row-lock waits by approximately 84%, but throughput decreased by 5.1%.  
This suggests that account contention is not the only factor affecting performance. 

## 6. Conclusion

Concurrent transaction processing significantly improves throughput while maintaining transaction correctness and balance consistency.

Increasing the worker count provides diminishing returns because of database contention and other possible resource limitations.

Throughput continued to increase up to 20 workers, so the maximum processing capacity was not established.

## 7. Limitations

- Application and database running on the same machine.
- Synthetic workload with deliberate account contention.
- Maximum tested worker count of 20.
- CPU, storage and connection pool utilization were not independently measured.
- MySQL lock statistics are server-wide measurements.
