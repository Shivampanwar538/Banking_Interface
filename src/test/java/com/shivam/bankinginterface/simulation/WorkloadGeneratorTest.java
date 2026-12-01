package com.shivam.bankinginterface.simulation;

import com.shivam.bankinginterface.model.TransactionRequest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;


class WorkloadGeneratorTest {
    private final WorkloadGenerator generator = new WorkloadGenerator();
    private final List<String> accounts = IntStream.rangeClosed(1, 50)
            .mapToObj(i -> String.format("BNC%06d", i)).toList();

    @Test
    void sameSeedGivesSameWorkloadOfTheRequestedSize() {
        List<TransactionRequest> first = generator.generate(1000, 42, accounts);

        assertEquals(1000, first.size());
        assertEquals(first, generator.generate(1000, 42, accounts));
    }

    @Test
    void everyHundredthRequestRepeatsThePreviousOne() {
        List<TransactionRequest> list = generator.generate(1000, 42, accounts);

        for (int i = 99; i < list.size(); i += 100) {
            assertEquals(list.get(i - 1), list.get(i));
        }
        assertEquals(990, list.stream().map(TransactionRequest::transactionId).distinct().count());
    }

    @Test
    void containsAllTypesAndSomeInvalidRequests() {
        List<TransactionRequest> list = generator.generate(2000, 42, accounts);
        Set<String> types = list.stream().map(TransactionRequest::type).collect(Collectors.toSet());

        assertTrue(types.containsAll(Set.of("DEPOSIT", "WITHDRAWAL", "TRANSFER", "REFUND")));
        assertTrue(list.stream().anyMatch(r -> r.amount().signum() < 0));
    }

    @Test
    void transfersNeverUseTheSameAccountOnBothSides() {
        for (TransactionRequest r : generator.generate(2000, 42, accounts)) {
            if (r.type().equals("TRANSFER")) {
                assertNotEquals(r.sourceAccount(), r.destinationAccount());
            }
        }
    }

    @Test
    void rejectsFewerThanTwoAccounts() {
        assertThrows(IllegalArgumentException.class, () -> generator.generate(10, 42, List.of("BNC000001")));
    }
}