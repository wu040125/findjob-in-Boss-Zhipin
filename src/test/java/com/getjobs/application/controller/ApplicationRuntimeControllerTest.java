package com.getjobs.application.controller;

import com.getjobs.worker.manager.PlaywrightManager;
import com.getjobs.worker.service.BossJobService;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ApplicationRuntimeControllerTest {
    @Test void limitChangesRequireLocalLauncherTokenAndIdleTask() {
        var jobs=mock(BossJobService.class);var quota=mock(com.getjobs.application.service.BossDailyQuota.class);
        var controller=new ApplicationRuntimeController(jobs,mock(PlaywrightManager.class),mock(ConfigurableApplicationContext.class));
        ReflectionTestUtils.setField(controller,"token","local-fixture");ReflectionTestUtils.setField(controller,"quota",quota);
        var request=new MockHttpServletRequest();request.setRemoteAddr("127.0.0.1");var update=new ApplicationRuntimeController.LimitRequest(37);
        assertEquals(403,controller.settings("wrong",request,update).getStatusCode().value());
        request.addHeader("Origin","https://example.test");assertEquals(403,controller.settings("local-fixture",request,update).getStatusCode().value());
        verify(quota,never()).setDailyLimit(anyInt());request.removeHeader("Origin");
        when(jobs.isRunning()).thenReturn(true);assertEquals(409,controller.settings("local-fixture",request,update).getStatusCode().value());
        when(jobs.isRunning()).thenReturn(false);when(quota.dailyLimit()).thenReturn(37);
        assertEquals(200,controller.settings("local-fixture",request,update).getStatusCode().value());verify(quota).setDailyLimit(37);
    }
    @Test void browserOriginsAndIncorrectTokensCannotCloseTheProcess() {
        var jobs=mock(BossJobService.class);var browser=mock(PlaywrightManager.class);var context=mock(ConfigurableApplicationContext.class);
        var controller=new ApplicationRuntimeController(jobs,browser,context);ReflectionTestUtils.setField(controller,"token","local-fixture");
        var request=new MockHttpServletRequest();request.setRemoteAddr("127.0.0.1");
        assertEquals(403,controller.shutdown("wrong",request).getStatusCode().value());
        request.addHeader("Origin","https://example.test");assertEquals(403,controller.shutdown("local-fixture",request).getStatusCode().value());
        verifyNoInteractions(jobs,browser,context);
    }
    @Test void shutdownWaitsForTaskExitAndClosesBrowserBeforeApplication() throws Exception {
        var jobs=mock(BossJobService.class);var browser=mock(PlaywrightManager.class);var context=mock(ConfigurableApplicationContext.class);
        var closed=new CountDownLatch(1);when(jobs.isRunning()).thenReturn(true,false);
        doAnswer(call->{closed.countDown();return null;}).when(context).close();
        var controller=new ApplicationRuntimeController(jobs,browser,context);ReflectionTestUtils.setField(controller,"token","local-fixture");
        var request=new MockHttpServletRequest();request.setRemoteAddr("127.0.0.1");
        assertEquals(202,controller.shutdown("local-fixture",request).getStatusCode().value());
        assertEquals("STOPPING",controller.status().get("state"));
        assertTrue(closed.await(3,TimeUnit.SECONDS));
        var order=inOrder(jobs,browser,context);order.verify(jobs).beginShutdown();order.verify(jobs,times(2)).isRunning();order.verify(browser).closeBossSession();order.verify(context).close();
    }
}
