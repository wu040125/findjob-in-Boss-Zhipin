package com.getjobs.worker.boss;

import com.getjobs.application.service.BossService;
import com.getjobs.worker.utils.Job;
import com.getjobs.worker.utils.PlaywrightUtil;
import com.microsoft.playwright.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BossRepeatChatTest {
    @ParameterizedTest
    @CsvSource({"立即沟通,false,true,false,fresh", "立即沟通,true,true,false,fresh", "继续沟通,false,false,false,fresh", "继续沟通,true,true,false,fresh", "立即沟通,,true,false,fresh", "继续沟通,,false,false,fresh", "已关闭,true,false,false,fresh", "继续沟通,true,false,true,fresh", "立即沟通,false,true,false,platform", "立即沟通,false,false,false,prior", "立即沟通,false,false,false,unready", "立即沟通,false,false,false,unconfirmed"})
    void sendsOnlyWhenButtonAndSwitchAllow(String text, Boolean enabled, boolean expected, boolean emptyMessages, String scenario) throws Exception {
        BossService service = mock(BossService.class);
        when(service.tryClaimPendingBossJob(anyString())).thenReturn(true);
        Boss boss = new Boss(service, null, null);
        BossConfig config = new BossConfig();
        config.setAllowRepeatChat(enabled);
        config.setSayHi("您好，希望进一步沟通。");
        config.setRepeatChatMessages(emptyMessages ? " \n\t" : "\n  自定义跟进消息  \n\n");
        config.setEnableAI(true);
        boss.setConfig(config);
        Page listing = mock(Page.class);
        Page detail = mock(Page.class);
        BrowserContext context = mock(BrowserContext.class);
        Locator more = mock(Locator.class);
        Locator button = mock(Locator.class);
        Locator input = mock(Locator.class);
        Locator send = mock(Locator.class);
        when(listing.locator(anyString())).thenReturn(more);
        when(more.count()).thenReturn(1);
        when(more.first()).thenReturn(more);
        when(more.getAttribute("href")).thenReturn("/job_detail/test.html");
        when(listing.context()).thenReturn(context);
        when(context.newPage()).thenReturn(detail);
        when(detail.locator("a.btn-startchat, a.op-btn-chat")).thenReturn(button);
        when(button.count()).thenReturn(1);
        when(button.first()).thenReturn(button);
        when(button.textContent()).thenReturn(text);
        when(detail.locator("div#chat-input.chat-input[contenteditable='true'], textarea.input-area")).thenReturn(input);
        when(input.count()).thenReturn(1);
        when(input.first()).thenReturn(input);
        when(input.isVisible()).thenReturn(true);
        when(input.evaluate(anyString())).thenReturn("textarea");
        when(detail.locator("div.send-message, button[type='send'].btn-send, button.btn-send")).thenReturn(send);
        when(send.count()).thenReturn(1);
        when(send.first()).thenReturn(send);
        var sendAttempts = new java.util.concurrent.atomic.AtomicInteger();
        doAnswer(invocation -> { sendAttempts.incrementAndGet(); return null; }).when(send).click();
        when(detail.evaluate(anyString(), any())).thenAnswer(invocation -> new org.json.JSONObject()
                .put("rootFound", !"unready".equals(scenario))
                .put("historyReady", !"unready".equals(scenario))
                .put("ownCount", "prior".equals(scenario) ? 1 : sendAttempts.get())
                .put("matchingCount", sendAttempts.get())
                .put("confirmedCount", "unconfirmed".equals(scenario) ? 0 : sendAttempts.get()).toString());
        boss.setPage(listing);
        var submission = Boss.class.getDeclaredMethod("resumeSubmission", String.class, Job.class);
        submission.setAccessible(true);
        Job job = new Job();
        if ("继续沟通".equals(text)) job.setJobInfo("已有会话不会调用AI重新分析此JD");
        try (var ignored = mockStatic(PlaywrightUtil.class);
             var navigators = mockConstruction(BossChatNavigator.class, (navigator, construction) -> {
                 when(navigator.greetingConfirmed()).thenReturn("platform".equals(scenario));
                 when(navigator.open(any(), anyBoolean(), anyBoolean(), any(), anyLong(),any(java.util.function.BooleanSupplier.class))).thenAnswer(invocation -> {
                     if(!((java.util.function.BooleanSupplier)invocation.getArgument(5)).getAsBoolean())return null;
                     button.click();
                     return new BossChatNavigator.Chat(detail, input, "继续沟通".equals(text));
                 });
             })) {
            assertEquals(expected, submission.invoke(boss, "Java", job));
            verify(navigators.constructed().getFirst()).close();
        }
        boolean opensChat = expected || !"fresh".equals(scenario);
        boolean sendsText = (expected && !"platform".equals(scenario)) || "unconfirmed".equals(scenario);
        verify(button, times(opensChat ? 1 : 0)).click();
        verify(input, times(sendsText ? 1 : 0)).fill("继续沟通".equals(text) ? "自定义跟进消息" : config.getSayHi());
        verify(send, times(sendsText ? 1 : 0)).click();
        if ("platform".equals(scenario) || (expected && sendsText)) verify(service).updateDeliveryStatus("test", null, "已投递");
        if ("prior".equals(scenario)) verify(service).updateDeliveryStatus("test", null, "结果待确认");
        if ("unconfirmed".equals(scenario)) verify(service).updateDeliveryStatus("test", null, "结果待确认");
    }

    @Test
    void selectsOnlyNonBlankLinesAndKeepsUserText() {
        BossConfig config = new BossConfig();
        config.setRepeatChatMessages("\r\n 第一条 \r\n\t\r\n第二条？\r\n");
        for (int i = 0; i < 100; i++) {
            assertTrue(java.util.Set.of("第一条", "第二条？").contains(config.randomRepeatChatMessage()));
        }
        config.setRepeatChatMessages(" \n\t\r\n");
        assertNull(config.randomRepeatChatMessage());
        config.setRepeatChatMessages(null);
        assertNull(config.randomRepeatChatMessage());
    }

    @Test
    void includesSixDefaultFollowUpMessages() {
        BossConfig config = new BossConfig();
        assertEquals(6, config.getRepeatChatMessages().lines().count());
        assertTrue(config.getRepeatChatMessages().contains("请问贵公司还招人吗？"));
    }
}
