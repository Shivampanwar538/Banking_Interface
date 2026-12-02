package com.shivam.bankinginterface.model;

import java.util.List;
import java.util.Map;

public record PageResult(List<Map<String, Object>> rows, long total, int page, int size) {}