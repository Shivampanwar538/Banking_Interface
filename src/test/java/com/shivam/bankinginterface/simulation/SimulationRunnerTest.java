package com.shivam.bankinginterface.simulation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;


/** Checks that invalid worker and queue limits are rejected. */
class SimulationRunnerTest {
    private final SimulationRunner runner = new SimulationRunner(null);

    /** Checks that a simulation must have at least one worker. */
    @Test
    void rejectsZeroWorkers() {
        assertThrows(IllegalArgumentException.class, () -> runner.run(List.of(), 0, 10));
    }

    /** Checks that a simulation must allow at least one in-flight request. */
    @Test
    void rejectsZeroQueueLimit() {
        assertThrows(IllegalArgumentException.class, () -> runner.run(List.of(), 5, 0));
    }
}