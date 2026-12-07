package com.getjobs.application.controller;

import com.getjobs.application.entity.BossJobDataEntity;
import com.getjobs.application.service.BossService;
import com.getjobs.worker.manager.PlaywrightManager;
import com.getjobs.worker.service.BossJobService;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BossJobsControllerTest {
    final BossService data=mock(BossService.class);
    final BossJobService jobs=mock(BossJobService.class);
    final PlaywrightManager browser=mock(PlaywrightManager.class);
    final BossJobsController controller=new BossJobsController(data,jobs,browser);
    @Test void viewUsesStoredIdWithAuthenticatedBrowserAndNeverStartsDelivery() {
        var row=new BossJobDataEntity();row.setEncryptId("safe-id");row.setJobUrl("https://untrusted.invalid/");
        when(data.savedJob(7)).thenReturn(row);
        assertEquals(200,controller.view(7).getStatusCode().value());
        verify(browser).openSavedBossJob("safe-id");verify(jobs,never()).startDelivery(any());
    }
    @Test void missingOrInvalidJobDoesNotOpenArbitraryUrl() {
        assertEquals(404,controller.view(7).getStatusCode().value());
        var row=new BossJobDataEntity();row.setEncryptId("../web/geek/chat?send=1");when(data.savedJob(7)).thenReturn(row);
        assertEquals(400,controller.view(7).getStatusCode().value());verify(browser,never()).openSavedBossJob(anyString());
    }
    @Test void runningOrClosingTaskBlocksViewingAndDeleting() {
        when(jobs.isRunning()).thenReturn(true);
        assertEquals(409,controller.view(7).getStatusCode().value());assertEquals(409,controller.clear().getStatusCode().value());
        verifyNoInteractions(data);
        when(jobs.isRunning()).thenReturn(false);when(jobs.isApplicationClosing()).thenReturn(true);
        assertEquals(409,controller.delete(7).getStatusCode().value());
    }
    @Test void deletionOnlyCallsInventoryOperation() {
        when(data.deleteJobInventory(null)).thenReturn(12);
        assertEquals(200,controller.clear().getStatusCode().value());
        verify(data).deleteJobInventory(null);verifyNoMoreInteractions(data);
        verify(browser,never()).openSavedBossJob(anyString());
    }
}
