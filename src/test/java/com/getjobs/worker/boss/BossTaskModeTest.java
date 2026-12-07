package com.getjobs.worker.boss;

import com.getjobs.application.service.BossService;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BossTaskModeTest {
    @Test void localModeNeverEntersSearchAndSearchModesNeverDrainLocalQueue() {
        for (var mode : BossTaskMode.values()) {
            var service = mock(BossService.class);
            var boss = new Boss(service, null, null);
            var config = new BossConfig();
            config.setTaskMode(mode);
            config.setCityCode(List.of());
            boss.setConfig(config);
            assertEquals(0, boss.execute());
            verify(service, times(mode == BossTaskMode.LOCAL_APPLY ? 1 : 0)).getPendingCollectedJobs();
        }
    }
    @Test void modesHaveUnambiguousSearchAndSendingSemantics() {
        assertFalse(BossTaskMode.SEARCH_ONLY.sends());
        assertTrue(BossTaskMode.SEARCH_ONLY.searches());
        assertTrue(BossTaskMode.SEARCH_AND_APPLY.sends());
        assertFalse(BossTaskMode.LOCAL_APPLY.searches());
    }
}
