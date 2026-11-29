package dev.omalauncher.widgets.runtime

import org.junit.Assert.assertEquals
import org.junit.Test

/** Phone build: a source that keeps failing is asked less and less often, not twice a minute for good. */
class RetryBackoffTest {
    @Test fun failuresDoubleTheWaitUpToAQuarterOfAnHour() {
        val minutes = (1..8).map { WidgetInstance.retryAfter(it) / 1000.0 / 60 }
        assertEquals(listOf(0.5, 1.0, 2.0, 4.0, 8.0, 15.0, 15.0, 15.0), minutes)
    }
}
