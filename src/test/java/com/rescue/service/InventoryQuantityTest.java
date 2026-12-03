package com.rescue.service;

import static org.junit.jupiter.api.Assertions.*;

import com.rescue.common.Problem;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class InventoryQuantityTest {
    @Test
    void rejectsHugeScientificNotationWithoutIntegerOverflow() {
        var amount = new BigDecimal("1e2147483647");
        assertThrows(Problem.class, () -> InventoryService.quantity(amount, false));
    }

    @Test
    void acceptsAndNormalizesLargestSupportedQuantity() {
        assertEquals(new BigDecimal("999999999.999"),
                InventoryService.quantity(new BigDecimal("999999999.999"), false));
        assertEquals(new BigDecimal("1.000"), InventoryService.quantity(BigDecimal.ONE, false));
        assertThrows(Problem.class, () -> InventoryService.quantity(new BigDecimal("1000000000"), false));
    }
}
