package com.getjobs.worker.boss;

import com.microsoft.playwright.PlaywrightException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BossBrowserClosedTest {
    @Test void recognizesClosureThroughWrappedDriverExceptionsWithoutMisclassifyingTimeouts() {
        assertTrue(BossBrowserClosed.causedBy(new PlaywrightException("Target page, context or browser has been closed")));
        assertTrue(BossBrowserClosed.causedBy(new RuntimeException(new PlaywrightException("TargetClosedError: page closed"))));
        assertTrue(BossBrowserClosed.causedBy(new BossBrowserClosed(new IllegalStateException("page state closed"))));
        assertFalse(BossBrowserClosed.causedBy(new PlaywrightException("Timeout 15000ms exceeded")));
        assertFalse(BossBrowserClosed.causedBy(new IllegalStateException("岗位不符合要求")));
    }
}
