package com.shivam.bankinginterface.simulation;

/** Summarizes request outcomes and elapsed time for one simulation run. */
public record RunResult(int workers, int total, int success, int rejected, int failed, int duplicate, long millis) {
    /** Calculates requests processed per second from the elapsed milliseconds. */
    public double tps() {
        return millis == 0 ? 0 : total * 1000.0 / millis;
    }
}