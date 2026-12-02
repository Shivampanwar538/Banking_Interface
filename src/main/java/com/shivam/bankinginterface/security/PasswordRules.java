package com.shivam.bankinginterface.security;

import com.shivam.bankinginterface.exception.BadRequestException;

public final class PasswordRules {
    private PasswordRules() {
    }

    public static void validate(String candidate, String current) {
        if (candidate == null || candidate.length() < 8) {
            throw new BadRequestException("The new password must have at least 8 characters");
        }
        if (candidate.length() > 72) {
            throw new BadRequestException("The new password can have at most 72 characters");
        }
        boolean letter = candidate.chars().anyMatch(Character::isLetter);
        boolean digit = candidate.chars().anyMatch(Character::isDigit);
        if (!letter || !digit) {
            throw new BadRequestException("The new password needs a letter and a digit");
        }
        if (candidate.equals(current)) {
            throw new BadRequestException("The new password must differ from the current one");
        }
    }
}