package com.getjobs.worker.manager;

import com.microsoft.playwright.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class BossWindowBackgroundTest {
    @TempDir Path profile;
    @Test void detailAndPopupStayInTheMinimizedChromeWindow() {
        assumeTrue("true".equals(System.getenv("BOSS_CHAT_DOM_TEST")));
        var manager=new PlaywrightManager();
        try {
            manager.runOnPlaywright(()->{
                var driver=Playwright.create();
                var context=driver.chromium().launchPersistentContext(profile,new BrowserType.LaunchPersistentContextOptions()
                        .setChannel("chrome").setHeadless(false));
                ReflectionTestUtils.setField(manager,"playwright",driver);ReflectionTestUtils.setField(manager,"context",context);
                context.route("**/*",route->route.fulfill(new Route.FulfillOptions().setContentType("text/html")
                        .setBody("<button onclick=\"window.open('/popup')\">fake apply</button>")));
                var page=context.newPage();page.navigate("https://fixture.getjobs.test/search");
                ReflectionTestUtils.setField(manager,"bossPage",page);
                manager.minimizeBossForTask();
                var detail=com.getjobs.worker.boss.BossBrowserPages.createBackground(page);detail.navigate("https://fixture.getjobs.test/detail");
                var popup=detail.waitForPopup(()->detail.locator("button").click());
                popup.waitForLoadState();
                for(var target:java.util.List.of(page,detail,popup)) {
                    var cdp=context.newCDPSession(target);
                    try { assertEquals("minimized",cdp.send("Browser.getWindowForTarget").getAsJsonObject("bounds").get("windowState").getAsString()); }
                    finally { cdp.detach(); }
                }
            });
        } finally { manager.destroy(); }
    }
}
