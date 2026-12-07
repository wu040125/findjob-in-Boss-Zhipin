package com.getjobs.application.config;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BossOnlyConfigurationTest {
    @Test void otherPlatformsCannotStartEvenThroughDirectApiCalls() {
        for (String platform : java.util.List.of("liepin", "51job", "zhilian")) {
            assertTrue(BossOnlyConfiguration.disabled("/api/" + platform + "/start"));
            assertTrue(BossOnlyConfiguration.disabled("/api/" + platform + "/login"));
        }
        assertFalse(BossOnlyConfiguration.disabled("/api/boss/start"));
        assertFalse(BossOnlyConfiguration.disabled("/api/boss/session"));
        assertTrue(BossOnlyConfiguration.disabled("/api/playwright/test-navigate"));
    }
}
