package dev.ic2recharged;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.ic2recharged.BatterySpec.*;

class BatterySpecTest {
    @Test void limits() {
        for (var spec : new BatterySpec[]{RE, ADVANCED, ENERGY, LAPOTRON}) {
            assertEquals(spec.rate(), spec.transfer(0, Double.POSITIVE_INFINITY, spec.tier(), true));
            assertEquals(0, spec.transfer(0, 100, spec.tier()-1, true));
            assertEquals(0.25, spec.transfer(spec.capacity()-0.25, 100, 4, true));
            assertEquals(0.5, spec.transfer(0.5, 100, 4, false));
            assertEquals(0, spec.transfer(0, 1, 4, false));
        }
    }
    @Test void invalidInputs() {
        assertEquals(0, RE.transfer(0, Double.NaN, 1, true));
        assertEquals(0, RE.transfer(1, -1, 1, false));
        assertEquals(0, RE.transfer(Double.NaN, 1, 1, false));
    }
}
