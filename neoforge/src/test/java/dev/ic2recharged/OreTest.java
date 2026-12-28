package dev.ic2recharged;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class OreTest {
    @Test void defaultDistribution() {
        assertEquals(3, Ore.values().length);
        assertEquals(25, Ore.TIN.attempts(64, 0));
        assertEquals(30, Ore.TIN.attempts(64, 1));
        assertEquals(8, Ore.LEAD.attempts(64, 0));
        assertEquals(20, Ore.URANIUM.attempts(64, 0));
        assertEquals(40, Ore.TIN.ceiling(64));
        assertEquals(64, Ore.LEAD.ceiling(64));
        assertEquals(64, Ore.URANIUM.ceiling(64));
        for (var ore : Ore.values()) {
            assertEquals(0, ore.attempts(64, -10));
            assertEquals(ore.maxY / 2, ore.ceiling(32));
            assertEquals(ore.count * 2, ore.attempts(128, 0));
        }
    }
}
