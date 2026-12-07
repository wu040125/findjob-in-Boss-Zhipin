package com.getjobs.worker.boss;

import com.getjobs.application.service.BossService;
import com.getjobs.worker.utils.Job;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** 验证实际投递入口：低于底线或口径不明时，不能打开聊天。 */
class BossSalaryGateTest {
    static Stream<Arguments> salaries() {
        return Stream.of(
                Arguments.of("5-6K", 0, false),
                Arguments.of("5-8K", 0, false),
                Arguments.of("6.5-8K", 0, false),
                Arguments.of("1.5-2.5K", 0, false),
                Arguments.of("7-10K", 0, true),
                Arguments.of("7.5-10.5K·13薪", 0, true),
                Arguments.of("8K/月", 0, true),
                Arguments.of("101-120K", 0, true),
                Arguments.of("101-120K", 100, false),
                Arguments.of("10-7K", 0, false),
                Arguments.of("面议", 0, false),
                Arguments.of("300-500元/天", 0, false),
                Arguments.of("底薪3K+提成20K", 0, false),
                Arguments.of("", 0, false),
                Arguments.of(null, 0, false));
    }

    @ParameterizedTest
    @MethodSource("salaries")
    void checksSalaryBeforeOpeningChat(String salary, int maximum, boolean mayContinue) throws Exception {
        Boss boss = new Boss(mock(BossService.class), null, null);
        BossConfig config = new BossConfig();
        config.setExpectedSalary(List.of(7, maximum));
        boss.setConfig(config);
        Page listing = mock(Page.class);
        Locator moreInfo = mock(Locator.class);
        when(listing.locator(anyString())).thenReturn(moreInfo);
        when(moreInfo.count()).thenReturn(0);
        boss.setPage(listing);
        Job job = new Job();
        job.setSalary(salary);
        var submit = Boss.class.getDeclaredMethod("resumeSubmission", String.class, Job.class);
        submit.setAccessible(true);

        assertEquals(false, submit.invoke(boss, "嵌入式", job));
        verify(listing, times(mayContinue ? 1 : 0)).locator("a.more-job-btn");
        verify(listing, never()).context();
    }

    @Test
    void previewDoesNotOpenChatEvenWhenSalaryQualifies() throws Exception {
        Boss boss = new Boss(mock(BossService.class), null, null);
        BossConfig config = new BossConfig();
        config.setExpectedSalary(List.of(7, 0));
        config.setDebugger(true);
        boss.setConfig(config);
        Page listing = mock(Page.class);
        boss.setPage(listing);
        Job job = new Job();
        job.setSalary("8-12K");
        var submit = Boss.class.getDeclaredMethod("resumeSubmission", String.class, Job.class);
        submit.setAccessible(true);

        assertEquals(false, submit.invoke(boss, "FAE", job));
        verifyNoInteractions(listing);
    }
}
