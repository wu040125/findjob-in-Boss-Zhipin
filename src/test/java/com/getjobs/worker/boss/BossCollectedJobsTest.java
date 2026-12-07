package com.getjobs.worker.boss;

import com.getjobs.application.entity.BossJobDataEntity;
import com.getjobs.application.service.BossService;
import com.getjobs.worker.utils.Job;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BossCollectedJobsTest {
    @Test
    void cachedJobWaitsForFreshSearchWhenCurrentFiltersCannotBeVerifiedFromCache() {
        var service = mock(BossService.class);
        var saved = new BossJobDataEntity();
        saved.setEncryptId("saved-job");
        saved.setJobName("嵌入式软件工程师");
        saved.setSalary("8-12K");
        when(service.getPendingCollectedJobs()).thenReturn(List.of(saved));
        var boss = new Boss(service, null, null);
        var config = new BossConfig();
        config.setCityCode(List.of());
        config.setJobType("1901");
        boss.setConfig(config);
        assertEquals(0, boss.execute());
        verify(service, never()).tryClaimPendingBossJob(anyString());
    }
    @Test
    void collectedJobStillHonorsCurrentOutsourcingExclusions() {
        BossService service = mock(BossService.class);
        BossJobDataEntity collected = new BossJobDataEntity();
        collected.setEncryptId("outsourced");
        collected.setSalary("8-12K");
        collected.setCompanyName("某外包公司");
        when(service.getPendingCollectedJobs()).thenReturn(List.of(collected));
        when(service.getBlackCompanies()).thenReturn(Set.of("外包"));
        Boss boss = new Boss(service, null, null);
        BossConfig config = new BossConfig();
        config.setCityCode(List.of());
        config.setExpectedSalary(List.of(7, 0));
        boss.setConfig(config);
        boss.prepare();
        assertEquals(0, boss.execute());
        verify(service, never()).tryClaimPendingBossJob(any());
    }

    @Test
    void deliveryModeRevisitsCollectedPendingJobsWithoutRequiringAnotherSearch() {
        BossService service = mock(BossService.class);
        BossJobDataEntity collected = new BossJobDataEntity();
        collected.setEncryptId("saved-job");
        collected.setEncryptUserId("saved-hr");
        collected.setJobName("嵌入式软件工程师");
        collected.setSalary("8-12K");
        collected.setLocation("深圳");
        when(service.getPendingCollectedJobs()).thenReturn(List.of(collected));
        Boss boss = new Boss(service, null, null);
        BossConfig config = new BossConfig();
        config.setCityCode(List.of());
        config.setExpectedSalary(List.of(7, 0));
        config.setDebugger(false);
        boss.setConfig(config);
        boss.setProgressCallback((message, current, total) -> {});
        boss.setPage(mock(Page.class));

        assertEquals(0, boss.execute());
        verify(service).tryClaimPendingBossJob("saved-job");
    }

    @Test
    void collectionModeNeverClaimsPreviouslyCollectedJobs() {
        BossService service = mock(BossService.class);
        Boss boss = new Boss(service, null, null);
        BossConfig config = new BossConfig();
        config.setDebugger(true);
        config.setCityCode(List.of());
        boss.setConfig(config);
        assertEquals(0, boss.execute());
        verify(service, never()).getPendingCollectedJobs();
        verify(service, never()).tryClaimPendingBossJob(any());
    }

    @Test
    void previouslyContactedOrClaimedJobDoesNotOpenAnotherChat() throws Exception {
        BossService service = mock(BossService.class);
        Boss boss = new Boss(service, null, null);
        BossConfig config = new BossConfig();
        config.setExpectedSalary(List.of(7, 0));
        boss.setConfig(config);
        Page listing = mock(Page.class);
        Locator more = mock(Locator.class);
        when(listing.locator("a.more-job-btn")).thenReturn(more);
        when(more.count()).thenReturn(1);
        when(more.first()).thenReturn(more);
        when(more.getAttribute("href")).thenReturn("/job_detail/already-contacted.html");
        boss.setPage(listing);
        Job job = new Job();
        job.setSalary("8-12K");
        var submit = Boss.class.getDeclaredMethod("resumeSubmission", String.class, Job.class);
        submit.setAccessible(true);

        assertEquals(false, submit.invoke(boss, "嵌入式", job));
        verify(listing, never()).context();
    }

    @Test
    void sameRunDoesNotReopenACollectedJobWhenSearchFindsItAgain() throws Exception {
        BossService service = mock(BossService.class);
        Boss boss = new Boss(service, null, null);
        boss.setConfig(new BossConfig());
        Page listing = mock(Page.class);
        Locator more = mock(Locator.class);
        when(listing.locator("a.more-job-btn")).thenReturn(more);
        when(more.count()).thenReturn(1);
        when(more.first()).thenReturn(more);
        when(more.getAttribute("href")).thenReturn("/job_detail/pending.html");
        boss.setPage(listing);
        var submit = Boss.class.getDeclaredMethod("resumeSubmission", String.class, Job.class);
        submit.setAccessible(true);
        assertEquals(false, submit.invoke(boss, "关键词一", new Job()));
        assertEquals(false, submit.invoke(boss, "关键词二", new Job()));
        verify(service, times(1)).tryClaimPendingBossJob("pending");
        verify(listing, never()).context();
    }

    @Test
    void failedJobDoesNotAbortTheNextJobAndBothReuseTheSameDetailPage() throws Exception {
        var service = mock(BossService.class);
        when(service.tryClaimPendingBossJob(anyString())).thenReturn(true);
        var boss = new Boss(service, null, null);
        var config = new BossConfig();
        config.setCityCode(List.of());
        boss.setConfig(config);
        var listing = mock(Page.class);
        var more = mock(Locator.class);
        var context = mock(com.microsoft.playwright.BrowserContext.class);
        var detail = mock(Page.class);
        when(listing.locator("a.more-job-btn")).thenReturn(more);
        when(more.count()).thenReturn(1);
        when(more.first()).thenReturn(more);
        when(more.getAttribute("href")).thenReturn("/job_detail/first.html", "/job_detail/second.html");
        when(listing.context()).thenReturn(context);
        when(context.newPage()).thenReturn(detail);
        when(detail.navigate(anyString(), any(Page.NavigateOptions.class))).thenThrow(new com.microsoft.playwright.PlaywrightException("模拟单岗位导航失败"));
        boss.setPage(listing);
        var submit = Boss.class.getDeclaredMethod("resumeSubmission", String.class, Job.class);
        submit.setAccessible(true);
        try (var ignored = mockStatic(com.getjobs.worker.utils.PlaywrightUtil.class)) {
            assertEquals(false, submit.invoke(boss, "关键词一", new Job()));
            assertEquals(false, submit.invoke(boss, "关键词二", new Job()));
        }
        verify(context, times(1)).newPage();
        verify(detail, never()).close();
        config.setDebugger(true);
        boss.execute();
        verify(detail, times(1)).close();
    }
}
