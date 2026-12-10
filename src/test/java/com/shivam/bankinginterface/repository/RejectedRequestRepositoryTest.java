package com.shivam.bankinginterface.repository;

import com.shivam.bankinginterface.model.RejectedRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;


/** Checks how malformed input is stored and identified. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RejectedRequestRepositoryTest {
    @Autowired RejectedRequestRepository repository;
    @Autowired JdbcTemplate jdbc;

    /** Builds a rejected request with an unsupported type and the supplied reference. */
    private RejectedRequest sample(String ref) {
        return new RejectedRequest(ref, "TXN-J1", "REFUND", "ATM", null, "ACC1000001", "10",
                "VALIDATION", "Invalid transaction type");
    }

    /** Checks that the original unsupported type is preserved. */
    @Test
    void storesMalformedRequestAsReceived() {
        repository.insert(sample("ref-1"));

        String type = jdbc.queryForObject(
                "select type from rejected_request where request_ref = 'ref-1'", String.class);
        assertEquals("REFUND", type);
    }

    /** Checks that rejected requests need distinct references. */
    @Test
    void refusesReusedReference() {
        repository.insert(sample("ref-2"));

        assertThrows(DuplicateKeyException.class, () -> repository.insert(sample("ref-2")));
    }
}