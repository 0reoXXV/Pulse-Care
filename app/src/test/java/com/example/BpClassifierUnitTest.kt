package com.example

import com.example.model.BpStatus
import com.example.model.classifyBloodPressure
import org.junit.Assert.assertEquals
import org.junit.Test

class BpClassifierUnitTest {
    @Test
    fun `classifies all six blood pressure status tiers accurately`() {
        assertEquals(BpStatus.LOW, classifyBloodPressure(85, 55))
        assertEquals(BpStatus.LOW, classifyBloodPressure(89, 72))
        assertEquals(BpStatus.LOW, classifyBloodPressure(108, 58))

        assertEquals(BpStatus.LOWER_THAN_NORMAL, classifyBloodPressure(95, 62))
        assertEquals(BpStatus.LOWER_THAN_NORMAL, classifyBloodPressure(96, 72))
        assertEquals(BpStatus.LOWER_THAN_NORMAL, classifyBloodPressure(112, 62))

        assertEquals(BpStatus.NORMAL, classifyBloodPressure(115, 75))
        assertEquals(BpStatus.NORMAL, classifyBloodPressure(100, 65))
        assertEquals(BpStatus.NORMAL, classifyBloodPressure(119, 79))

        assertEquals(BpStatus.HIGHER_THAN_NORMAL, classifyBloodPressure(120, 76))
        assertEquals(BpStatus.HIGHER_THAN_NORMAL, classifyBloodPressure(135, 86))
        assertEquals(BpStatus.HIGHER_THAN_NORMAL, classifyBloodPressure(116, 84))

        assertEquals(BpStatus.HIGH, classifyBloodPressure(140, 88))
        assertEquals(BpStatus.HIGH, classifyBloodPressure(132, 95))
        assertEquals(BpStatus.HIGH, classifyBloodPressure(179, 119))

        assertEquals(BpStatus.VERY_HIGH, classifyBloodPressure(180, 100))
        assertEquals(BpStatus.VERY_HIGH, classifyBloodPressure(160, 120))
    }
}
