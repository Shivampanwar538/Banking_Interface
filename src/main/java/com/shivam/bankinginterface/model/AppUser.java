package com.shivam.bankinginterface.model;

import java.io.Serializable;

/** Holds login details, role and links to a customer or branch. */
public record AppUser(long userId, String username, String passwordHash, String role, Long customerId, Long branchId, boolean mustChangePassword) implements Serializable {}