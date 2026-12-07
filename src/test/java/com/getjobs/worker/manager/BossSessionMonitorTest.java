package com.getjobs.worker.manager;

import com.microsoft.playwright.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class BossSessionMonitorTest {
    @Test void anonymousProfileCookiesDoNotPreventRestoringTheSavedLoginCookie() {
        var manager = spy(new PlaywrightManager());
        var driver = mock(Playwright.class);
        var chromium = mock(BrowserType.class);
        var context = mock(BrowserContext.class);
        var page = mock(Page.class);
        var cookies = mock(com.getjobs.application.service.CookieService.class);
        var saved = new com.getjobs.application.entity.CookieEntity();
        saved.setCookieValue("[{\"name\":\"wt2\",\"value\":\"fixture-only\",\"domain\":\".zhipin.com\",\"path\":\"/\"}]");
        when(cookies.getCookieByPlatform("boss")).thenReturn(saved);
        ReflectionTestUtils.setField(manager, "cookieService", cookies);
        doReturn(driver).when(manager).createPlaywright();
        when(driver.chromium()).thenReturn(chromium);
        when(chromium.launchPersistentContext(any(java.nio.file.Path.class), any(BrowserType.LaunchPersistentContextOptions.class))).thenReturn(context);
        when(context.newPage()).thenReturn(page);
        when(context.pages()).thenReturn(List.of());
        when(context.cookies(anyString())).thenReturn(List.of(new com.microsoft.playwright.options.Cookie("anonymous", "fixture")));
        when(page.url()).thenReturn("https://www.zhipin.com/web/geek/jobs");
        when(page.evaluate(anyString())).thenReturn("{}");
        var cdp=mock(CDPSession.class);when(context.newCDPSession(page)).thenReturn(cdp);
        var window=new com.google.gson.JsonObject();window.addProperty("windowId",7);
        when(cdp.send("Browser.getWindowForTarget")).thenReturn(window);
        try {
            manager.connectBossBackground();
            verify(context).addCookies(argThat(values -> values.stream().anyMatch(cookie -> cookie.name.equals("wt2"))));
            assertFalse(manager.isBossTaskReady(), "恢复 Cookie 不代表已确认登录");
        } finally { manager.destroy(); }
    }
    @Test void loginAndTaskChecksReuseOneVisibleChromeWithoutRestartingItsSession() {
        var manager = spy(new PlaywrightManager());
        var driver = mock(Playwright.class);
        var chromium = mock(BrowserType.class);
        var context = mock(BrowserContext.class);
        var page = mock(Page.class);
        doReturn(driver).when(manager).createPlaywright();
        when(driver.chromium()).thenReturn(chromium);
        when(chromium.launchPersistentContext(any(java.nio.file.Path.class), any(BrowserType.LaunchPersistentContextOptions.class))).thenReturn(context);
        when(context.newPage()).thenReturn(page);
        when(context.pages()).thenReturn(List.of());
        when(context.cookies(anyString())).thenReturn(List.of());
        when(page.url()).thenReturn("https://www.zhipin.com/web/geek/jobs");
        when(page.evaluate(anyString())).thenReturn("{\"authenticated\":true}");
        var cdp=mock(CDPSession.class);
        when(context.newCDPSession(page)).thenReturn(cdp);
        var window=new com.google.gson.JsonObject();window.addProperty("windowId",7);
        when(cdp.send("Browser.getWindowForTarget")).thenReturn(window);
        try {
            manager.connectBossBackground();
            manager.openBossLoginWindow();
            assertTrue(manager.isBossTaskReady(), "可视Chrome也可以后台执行任务");
            manager.connectBossBackground();
            var options = org.mockito.ArgumentCaptor.forClass(BrowserType.LaunchPersistentContextOptions.class);
            var profiles = org.mockito.ArgumentCaptor.forClass(java.nio.file.Path.class);
            verify(chromium, times(1)).launchPersistentContext(profiles.capture(), options.capture());
            assertEquals(List.of(false), options.getAllValues().stream().map(option -> option.headless).toList());
            assertEquals(1, profiles.getAllValues().stream().distinct().count());
            verify(context, times(1)).newPage();
            verify(context, never()).close();
            verify(page,never()).bringToFront();
            verify(cdp,atLeastOnce()).send(eq("Browser.setWindowBounds"),argThat(json -> "minimized".equals(json.getAsJsonObject("bounds").get("windowState").getAsString())));
            assertNull(manager.getLiepinPage());
            assertNull(manager.getJob51Page());
            assertNull(manager.getZhilianPage());
        } finally { manager.destroy(); }
    }
    @Test void checkingCachedStatusNeverLaunchesABrowser() {
        var manager = new PlaywrightManager();
        try {
            assertEquals("STOPPED", manager.getBossSessionStatus().get("state"));
            manager.scheduledLoginCheck();
            assertFalse(manager.isInitialized());
        } finally { manager.destroy(); }
    }

    @Test void passiveProbeReadsExistingPageWithoutNavigationOrNetworkRequest() {
        var manager = new PlaywrightManager();
        Page page = mock(Page.class);
        BrowserContext context = mock(BrowserContext.class);
        ReflectionTestUtils.setField(manager, "playwright", mock(Playwright.class));
        ReflectionTestUtils.setField(manager, "context", context);
        ReflectionTestUtils.setField(manager, "bossPage", page);
        when(page.url()).thenReturn("https://www.zhipin.com/web/geek/jobs");
        when(page.evaluate(anyString())).thenReturn("{\"authenticated\":true,\"loginVisible\":false,\"challenge\":false}");
        when(context.cookies(anyString())).thenReturn(List.of());
        try {
            manager.refreshBossSession();
            assertEquals("READY", manager.getBossSessionStatus().get("state"));
            verify(page, never()).navigate(anyString());
            verify(page, never()).reload();
            verify(context, never()).newPage();
            verify(context, never()).request();
            verify(page, never()).bringToFront();
        } finally { manager.destroy(); }
    }
}
