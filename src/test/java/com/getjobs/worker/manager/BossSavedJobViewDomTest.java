package com.getjobs.worker.manager;

import com.microsoft.playwright.*;
import com.microsoft.playwright.options.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

/** 路由全拦截的模拟站点：证明查看复用Context及Cookie，不访问真实BOSS。 */
@EnabledIfEnvironmentVariable(named="BOSS_CHAT_DOM_TEST",matches="true")
class BossSavedJobViewDomTest {
    @org.junit.jupiter.api.io.TempDir Path profile;
    @Test void repeatedManualViewsReuseLoggedInContextAndSingleViewTabWithoutSending() {
        var manager=new PlaywrightManager();var requests=new AtomicInteger();
        try {
            manager.callOnPlaywright(() -> {
                var driver=Playwright.create();var options=new BrowserType.LaunchPersistentContextOptions().setHeadless(true);
                String executable=System.getenv("BOSS_TEST_CHROME");if(executable!=null)options.setExecutablePath(Path.of(executable));
                var context=driver.chromium().launchPersistentContext(profile,options);
                context.addCookies(java.util.List.of(new Cookie("fixture_session","saved").setDomain("www.zhipin.com").setPath("/")));
                context.route("**/*", route -> {
                    requests.incrementAndGet();
                    assertTrue(route.request().url().startsWith("https://www.zhipin.com/job_detail/"));
                    assertEquals("GET",route.request().method());
                    route.fulfill(new Route.FulfillOptions().setContentType("text/html").setBody("<p>fixture job</p>"));
                });
                ReflectionTestUtils.setField(manager,"playwright",driver);
                ReflectionTestUtils.setField(manager,"context",context);
                ReflectionTestUtils.setField(manager,"bossPage",context.pages().getFirst());
                return null;
            });
            manager.openSavedBossJob("first");manager.openSavedBossJob("second");
            manager.callOnPlaywright(() -> {
                var context=(BrowserContext)ReflectionTestUtils.getField(manager,"context");
                var view=(Page)ReflectionTestUtils.getField(manager,"manualViewPage");
                assertSame(context,view.context());assertEquals(2,context.pages().size());
                assertEquals("https://www.zhipin.com/job_detail/second.html",view.url());
                assertEquals("fixture_session=saved",view.evaluate("() => document.cookie"));
                return null;
            });
            assertEquals(2,requests.get(),"仅两次查看导航，没有聊天或发送请求");
        } finally {manager.destroy();}
    }
}
