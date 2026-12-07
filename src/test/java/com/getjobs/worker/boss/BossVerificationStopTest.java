package com.getjobs.worker.boss;

import com.getjobs.application.service.BossService;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class BossVerificationStopTest {
    @Test
    void stoppedTaskDoesNotEnterABlockingConsoleVerificationWait() throws Exception {
        Boss boss = new Boss(mock(BossService.class), null, null);
        boss.setShouldStopCallback(() -> true);
        Page page = mock(Page.class);
        when(page.url()).thenReturn("https://www.zhipin.com/web/geek/job");
        var wait = Boss.class.getDeclaredMethod("waitForSliderVerify", Page.class);
        wait.setAccessible(true);
        wait.invoke(boss, page);
        verifyNoInteractions(page);
    }
}
