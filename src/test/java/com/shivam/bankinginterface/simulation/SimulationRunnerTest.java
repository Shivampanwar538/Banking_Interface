package com.shivam.bankinginterface.simulation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;


class SimulationRunnerTest {
    private final SimulationRunner runner = new SimulationRunner(null);

    @Test
    void rejectsZeroWorkers() {
        assertThrows(IllegalArgumentException.class, () -> runner.run(List.of(), 0, 10));
    }

    @Test
    void rejectsZeroQueueLimit() {
        assertThrows(IllegalArgumentException.class, () -> runner.run(List.of(), 5, 0));
    }
}