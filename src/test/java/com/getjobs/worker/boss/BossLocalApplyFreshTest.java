package com.getjobs.worker.boss;

import com.getjobs.application.service.BossService;
import com.getjobs.worker.utils.*;
import com.microsoft.playwright.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class BossLocalApplyFreshTest {
    @Test void oldMatchingSearchProofCannotBypassChangedSalaryInCurrentDetail() throws Exception {
        var service=mock(BossService.class);when(service.tryClaimPendingBossJob("job")).thenReturn(true);
        when(service.hasMatchingSearchProof(anyString(),any())).thenReturn(true);
        var boss=new Boss(service,null,null);var config=new BossConfig();config.setTaskMode(BossTaskMode.LOCAL_APPLY);
        config.setExpectedSalary(List.of(7,0));config.setCityCode(List.of());boss.setConfig(config);boss.setProgressCallback((m,c,t)->{});
        var main=mock(Page.class);var detail=mock(Page.class);var response=mock(Response.class);boss.setPage(main);
        when(response.text()).thenReturn("{\"zpData\":{\"jobInfo\":{\"encryptId\":\"job\",\"salaryDesc\":\"5-6K\",\"locationName\":\"深圳\"}}}");
        when(detail.waitForResponse(any(java.util.function.Predicate.class),any(Page.WaitForResponseOptions.class),any(Runnable.class))).thenAnswer(call->{((Runnable)call.getArgument(2)).run();return response;});
        var submit=Boss.class.getDeclaredMethod("resumeSubmission",String.class,Job.class,String.class);submit.setAccessible(true);
        var job=new Job();job.setSalary("8-12K");
        try(var pages=mockStatic(BossBrowserPages.class);var sleeps=mockStatic(PlaywrightUtil.class)) {
            pages.when(()->BossBrowserPages.createBackground(main)).thenReturn(detail);
            assertEquals(false,submit.invoke(boss,"本地",job,"https://www.zhipin.com/job_detail/job.html"));
        }
        verify(detail).waitForResponse(any(java.util.function.Predicate.class),any(Page.WaitForResponseOptions.class),any(Runnable.class));
        verify(service).rejectJob(eq("job"),anyString());verify(service).finishBossJobClaim("job",false);
        verify(service,never()).recordContactAttempt(anyString());
    }
}
