package com.shivam.bankinginterface.simulation;

public record RunResult(int workers, int total, int success, int rejected, int failed, int duplicate, long millis) {
    public double tps() {
        return millis == 0 ? 0 : total * 1000.0 / millis;
    }
}