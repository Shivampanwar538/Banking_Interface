package com.shivam.bankinginterface.simulation;

import com.shivam.bankinginterface.model.TransactionRequest;
import com.shivam.bankinginterface.model.TransactionResult;
import com.shivam.bankinginterface.service.TransactionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Runs transaction requests concurrently and counts their outcomes. */
@Component
public class SimulationRunner {
    private final TransactionService service;

    /** Uses the same transaction service as the banking API. */
    public SimulationRunner(TransactionService service) {
        this.service = service;
    }

    private static final Logger log = LoggerFactory.getLogger(SimulationRunner.class);

    /** Limits the number of queued and running requests while workers process the batch. */
    public RunResult run(List<TransactionRequest> requests, int workers, int queueLimit) throws InterruptedException {

        if (workers <= 0 || queueLimit <= 0) {
            throw new IllegalArgumentException("Workers and queue limit must be positive");
        }

        ExecutorService pool = Executors.newFixedThreadPool(workers);

        try {
            Semaphore permits = new Semaphore(queueLimit);

            AtomicInteger success = new AtomicInteger();
            AtomicInteger rejected = new AtomicInteger();
            AtomicInteger failed = new AtomicInteger();
            AtomicInteger duplicate = new AtomicInteger();

            long start = System.nanoTime();

            for (TransactionRequest request : requests) {
                permits.acquire();

                pool.submit(() -> {
                    try {
                        TransactionResult result = service.process(request);

                        switch (result.status()) {
                            case "SUCCESS" -> success.incrementAndGet();
                            case "REJECTED" -> rejected.incrementAndGet();
                            case "FAILED" -> failed.incrementAndGet();
                            case "DUPLICATE" -> duplicate.incrementAndGet();
                            default -> failed.incrementAndGet();
                        }
                    } catch (RuntimeException e) {
                        failed.incrementAndGet();
                        log.error("Unexpected error while processing a simulated request", e);
                    } finally {
                        permits.release();
                    }
                });
            }

            pool.shutdown();

            if (!pool.awaitTermination(1, TimeUnit.HOURS)) {
                throw new IllegalStateException("Simulation timed out");
            }

            long millis = (System.nanoTime() - start) / 1_000_000;

            return new RunResult(
                    workers,
                    requests.size(),
                    success.get(),
                    rejected.get(),
                    failed.get(),
                    duplicate.get(),
                    millis
            );

        } finally {
            pool.shutdownNow();
        }
    }
}