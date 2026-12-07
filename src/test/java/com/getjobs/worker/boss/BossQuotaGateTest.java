package com.getjobs.worker.boss;

import com.getjobs.application.service.*;
import com.getjobs.worker.utils.*;
import com.microsoft.playwright.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class BossQuotaGateTest {
    @Test void noQuotaPreventsTheFirstContactClickAndReleasesTheUnsentJob() throws Exception {
        var service=mock(BossService.class);when(service.tryClaimPendingBossJob("job")).thenReturn(true);
        var quota=mock(BossDailyQuota.class);when(quota.snapshot()).thenReturn(new BossDailyQuota.Snapshot("2026-12-01",120,120,120,0,0,0));
        var boss=new Boss(service,null,null);ReflectionTestUtils.setField(boss,"dailyQuota",quota);
        var config=new BossConfig();config.setExpectedSalary(List.of(7,0));boss.setConfig(config);
        boss.setProgressCallback((message,current,total)->{});
        var page=mock(Page.class);var context=mock(BrowserContext.class);var detail=mock(Page.class);var more=mock(Locator.class);var contact=mock(Locator.class);
        when(page.locator("a.more-job-btn")).thenReturn(more);when(more.count()).thenReturn(1);when(more.first()).thenReturn(more);when(more.getAttribute("href")).thenReturn("/job_detail/job.html");
        when(page.context()).thenReturn(context);when(context.newPage()).thenReturn(detail);
        when(detail.locator("a.btn-startchat, a.op-btn-chat")).thenReturn(contact);when(contact.count()).thenReturn(1);when(contact.first()).thenReturn(contact);when(contact.textContent()).thenReturn("立即沟通");
        boss.setPage(page);var job=new Job();job.setSalary("8-12K");
        var submit=Boss.class.getDeclaredMethod("resumeSubmission",String.class,Job.class);submit.setAccessible(true);
        try(var ignored=mockStatic(PlaywrightUtil.class)){assertEquals(false,submit.invoke(boss,"嵌入式",job));}
        verify(contact,never()).click(argThat(options -> options!=null&&!Boolean.TRUE.equals(options.trial)));verify(contact,never()).click();
        verify(service,never()).recordContactAttempt(anyString());
        verify(service).finishBossJobClaim("job",false);verify(quota).reserve("job");
    }
}
