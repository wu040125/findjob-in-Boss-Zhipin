package com.getjobs.application.controller;

import com.getjobs.worker.manager.PlaywrightManager;
import com.getjobs.worker.service.BossJobService;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BossSessionControllerTest {
    @Test void cachedHeartbeatDoesNotTriggerInitializationOrRefresh() {
        var manager = mock(PlaywrightManager.class);
        var jobs = mock(BossJobService.class);
        when(manager.getBossSessionStatus()).thenReturn(Map.of("state", "STOPPED"));
        var controller = new BossSessionController(manager, jobs);
        assertEquals("STOPPED", controller.status().get("state"));
        verify(manager, never()).ensureReady();
        verify(manager, never()).refreshBossSession();
    }
    @Test void browserModeCannotChangeDuringAJobOrQueuedOperation() {
        var manager = mock(PlaywrightManager.class);
        var jobs = mock(BossJobService.class);
        var controller = new BossSessionController(manager, jobs);
        when(jobs.isRunning()).thenReturn(true);
        assertEquals(409, controller.login().getStatusCode().value());
        assertEquals(409, controller.background().getStatusCode().value());
        verify(manager, never()).openBossLoginWindow();
        when(jobs.isRunning()).thenReturn(false);
        when(manager.isPlaywrightBusy()).thenReturn(true);
        assertEquals(409, controller.close().getStatusCode().value());
    }
}
