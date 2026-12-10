package com.shivam.bankinginterface.model;

import java.util.List;
import java.util.Map;

/** Holds one page of rows and the total number of matching rows. */
public record PageResult(List<Map<String, Object>> rows, long total, int page, int size) {}