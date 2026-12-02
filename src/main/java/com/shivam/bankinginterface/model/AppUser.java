package com.shivam.bankinginterface.model;

import java.io.Serializable;

public record AppUser(long userId, String username, String passwordHash, String role, Long customerId, Long branchId, boolean mustChangePassword) implements Serializable {}