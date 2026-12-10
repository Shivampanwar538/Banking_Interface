package com.shivam.bankinginterface;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Starts the Spring Boot banking application. */
@SpringBootApplication
public class BmsApplication {

	/** Launches the application with the supplied command-line arguments. */
	public static void main(String[] args) {
		SpringApplication.run(BmsApplication.class, args);
	}

}
