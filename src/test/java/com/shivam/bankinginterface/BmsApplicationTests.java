package com.shivam.bankinginterface;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** Checks that Spring can start the banking application. */
@SpringBootTest
@ActiveProfiles("test")
class BmsApplicationTests {

	/** Passes when Spring creates the application context. */
	@Test
	void contextLoads() {
	}

}
