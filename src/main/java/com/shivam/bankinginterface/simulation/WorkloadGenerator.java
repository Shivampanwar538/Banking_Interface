package com.shivam.bankinginterface.simulation;

import com.shivam.bankinginterface.model.TransactionRequest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Builds repeatable transaction batches for simulations. */
public class WorkloadGenerator {
    private static final List<String> CHANNELS = List.of("ATM", "INTERNET", "BRANCH", "MOBILE", "UPI");

    /** Mixes deposits, withdrawals and transfers with planned invalid and duplicate requests. */
    public List<TransactionRequest> generate(int count, long seed, List<String> accounts) {
        if (accounts.size() < 2) {
            throw new IllegalArgumentException("at least two accounts are needed");
        }
        Random random = new Random(seed);
        List<TransactionRequest> requests = new ArrayList<>(count);
        int hotCount = Math.max(2, accounts.size() / 10);
        for (int i = 0; i < count; i++) {
            String id = "SIM" + String.format("%07d", i);
            int roll = random.nextInt(100);
            String type = roll < 40 ? "DEPOSIT" : roll < 70 ? "WITHDRAWAL" : "TRANSFER";
            String channel = CHANNELS.get(random.nextInt(CHANNELS.size()));
            BigDecimal amount = BigDecimal.valueOf(10 + random.nextInt(1991));
            String source = null;
            String destination = null;
            String account = pick(random, accounts, hotCount);
            if (type.equals("DEPOSIT")) {
                destination = account;
            } else if (type.equals("WITHDRAWAL")) {
                source = account;
            } else {
                source = account;
                do {
                    destination = pick(random, accounts, hotCount);
                } while (source.equals(destination));
            }
            if (i % 200 == 150) {
                amount = new BigDecimal("-5");
            }
            if (i % 500 == 250) {
                type = "REFUND";
            }
            if (i % 100 == 99) {
                requests.add(requests.get(i - 1));
                continue;
            }
            requests.add(new TransactionRequest(id, source, destination, amount, type, channel));

        }
        return requests;
    }

    /** Gives a small group of accounts extra traffic to exercise concurrent updates. */
    private String pick(Random random, List<String> accounts, int hotCount) {
        return random.nextInt(100) < 50 ? accounts.get(random.nextInt(hotCount)) : accounts.get(random.nextInt(accounts.size()));
    }
}