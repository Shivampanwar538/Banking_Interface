package com.shivam.bankinginterface.security;

import java.security.SecureRandom;

/** Generates temporary passwords for new logins. */
public final class TemporaryPassword {
    static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Keeps password generation available through the static method only. */
    private TemporaryPassword() {
    }

    /** Picks ten characters using a secure random generator. */
    public static String generate() {
        StringBuilder password = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            password.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return password.toString();
    }
}