package com.shivam.bankinginterface.simulation;

import com.shivam.bankinginterface.model.TransactionRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;


/** Checks transaction outcomes and balances after a small concurrent run. */
@SpringBootTest
@ActiveProfiles("test")
class SimulationSmokeTest {
    private static final List<String> ACCOUNTS = IntStream.rangeClosed(1, 10)
            .mapToObj(i -> String.format("ACC10000%02d", i)).toList();

    @Autowired SimulationRunner runner;
    @Autowired JdbcTemplate jdbc;

    /** Restores the starting state before the simulation. */
    @BeforeEach void before() { reset(); }
    /** Clears simulation records and restores balances after the test. */
    @AfterEach void after() { reset(); }

    /** Removes simulation rows and resets the ten test accounts. */
    private void reset() {
        jdbc.update("delete from transaction_audit where transaction_id like 'SIM%'");
        jdbc.update("delete from failed_transaction where transaction_id like 'SIM%'");
        jdbc.update("delete from bank_transaction where transaction_id like 'SIM%'");
        jdbc.update("delete from rejected_request where transaction_id like 'SIM%'");
        jdbc.update("update account set balance = 1000 + 500 * (account_id - 1) where account_id between 1 and 10");
    }

    /** Sums the balances of the ten simulation accounts. */
    private BigDecimal totalBalance() {
        return jdbc.queryForObject("select sum(balance) from account where account_id between 1 and 10", BigDecimal.class);
    }

    /** Sums successful simulation amounts for the given transaction type. */
    private BigDecimal successfulTotal(String type) {
        return jdbc.queryForObject("select coalesce(sum(amount), 0) from bank_transaction "
                + "where transaction_id like 'SIM%' and status = 'SUCCESS' and type = ?", BigDecimal.class, type);
    }

    /** Checks outcomes and the expected closing balance after 500 requests on five workers. */
    @Test
    void smallRunKeepsTheBooksConsistent() throws Exception {
        List<TransactionRequest> requests = new WorkloadGenerator().generate(500, 42, ACCOUNTS);
        BigDecimal before = totalBalance();

        RunResult result = runner.run(requests, 5, 100);

        assertEquals(500, result.success() + result.rejected() + result.failed() + result.duplicate());
        assertEquals(0, result.failed());
        assertEquals(5, result.duplicate());
        assertEquals(0, jdbc.queryForObject("select count(*) from account where balance < 0", Integer.class));

        BigDecimal expected = before.add(successfulTotal("DEPOSIT")).subtract(successfulTotal("WITHDRAWAL"));
        assertEquals(0, totalBalance().compareTo(expected));
    }
}