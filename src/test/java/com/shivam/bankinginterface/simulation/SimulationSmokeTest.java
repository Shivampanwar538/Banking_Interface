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

/**
 * WHAT WE TEST: a 500-request run on 5 workers keeps the books consistent (the trial run before the big benchmark).
 * WITH WHAT: the generator and SimulationRunner against the bankinginterface_test schema, using seed accounts 1 to 10,
 *            then checks outcome counts, no negative balance, and that total money matches the successful deposits
 *            and withdrawals.
 */
@SpringBootTest
@ActiveProfiles("test")
class SimulationSmokeTest {
    private static final List<String> ACCOUNTS = IntStream.rangeClosed(1, 10)
            .mapToObj(i -> String.format("ACC10000%02d", i)).toList();

    @Autowired SimulationRunner runner;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach void before() { reset(); }
    @AfterEach void after() { reset(); }

    private void reset() {
        jdbc.update("delete from transaction_audit where transaction_id like 'SIM%'");
        jdbc.update("delete from failed_transaction where transaction_id like 'SIM%'");
        jdbc.update("delete from bank_transaction where transaction_id like 'SIM%'");
        jdbc.update("delete from rejected_request where transaction_id like 'SIM%'");
        jdbc.update("update account set balance = 1000 + 500 * (account_id - 1) where account_id between 1 and 10");
    }

    private BigDecimal totalBalance() {
        return jdbc.queryForObject("select sum(balance) from account where account_id between 1 and 10", BigDecimal.class);
    }

    private BigDecimal successfulTotal(String type) {
        return jdbc.queryForObject("select coalesce(sum(amount), 0) from bank_transaction "
                + "where transaction_id like 'SIM%' and status = 'SUCCESS' and type = ?", BigDecimal.class, type);
    }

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