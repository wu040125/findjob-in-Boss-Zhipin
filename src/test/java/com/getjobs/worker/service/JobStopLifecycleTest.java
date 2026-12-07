package com.getjobs.worker.service;

import com.getjobs.application.service.ConfigService;
import com.getjobs.worker.manager.PlaywrightManager;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.ObjectProvider;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JobStopLifecycleTest {
    @org.junit.jupiter.api.Test void closedBrowserEndsTaskWithReadableMessageWithoutDriverStack() {
        var manager=mock(PlaywrightManager.class);
        doThrow(new com.microsoft.playwright.PlaywrightException("TargetClosedError: Target page, context or browser has been closed coreBundle.js")).when(manager).ensureReady();
        var service=new BossJobService(manager,mock(ConfigService.class),mock(ObjectProvider.class));
        var messages=new java.util.ArrayList<String>();service.executeDelivery(event->messages.add(event.getMessage()));
        assertFalse(service.isRunning());assertTrue(messages.stream().anyMatch(text->text.contains("已关闭")));
        assertTrue(messages.stream().noneMatch(text->text.contains("coreBundle.js")||text.contains("TargetClosedError")));
    }
    static Stream<Function<PlaywrightManager, JobPlatformService>> platforms() {
        return Stream.of(
                manager -> new BossJobService(manager, mock(ConfigService.class), mock(ObjectProvider.class)),
                manager -> new LiepinJobService(manager, mock(ConfigService.class), mock(ObjectProvider.class)),
                manager -> new Job51JobService(manager, mock(ObjectProvider.class), mock(ConfigService.class)),
                manager -> new ZhilianJobService(manager, mock(ObjectProvider.class), mock(ConfigService.class)));
    }

    @ParameterizedTest
    @MethodSource("platforms")
    void queuedTaskCanBeStoppedWithoutPretendingItHasAlreadyExited(
            Function<PlaywrightManager, JobPlatformService> factory) throws Exception {
        PlaywrightManager manager = mock(PlaywrightManager.class);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(invocation -> {
            entered.countDown();
            assertTrue(release.await(3, TimeUnit.SECONDS));
            return null;
        }).when(manager).ensureReady();
        JobPlatformService service = factory.apply(manager);
        CompletableFuture<Void> worker = CompletableFuture.runAsync(() -> service.executeDelivery(message -> {}));
        try {
            assertTrue(entered.await(2, TimeUnit.SECONDS));
            assertTrue(service.isRunning(), "排队或初始化中的任务也必须保留停止入口");
            service.stopDelivery();
            assertEquals(true, service.getStatus().get("stopRequested"));
            assertTrue(service.isRunning(), "发出停止请求不能直接伪造任务已经退出");
        } finally {
            release.countDown();
            worker.get(3, TimeUnit.SECONDS);
        }
        assertFalse(service.isRunning());
        assertEquals(false, service.getStatus().get("stopRequested"));
        verify(manager, never()).callOnPlaywright(any());
    }
}
