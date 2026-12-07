package com.getjobs.worker.boss;

import com.microsoft.playwright.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** 仅使用路由拦截的模拟网页，不连接招聘网站，也不发送任何消息。 */
@EnabledIfEnvironmentVariable(named = "BOSS_CHAT_DOM_TEST", matches = "true")
class BossChatNavigatorDomTest {
    static Playwright playwright;
    static Browser browser;
    BrowserContext context;
    Page page;

    @BeforeAll static void launch() {
        var environment = new java.util.HashMap<>(System.getenv());
        environment.put("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1");
        playwright = Playwright.create(new Playwright.CreateOptions().setEnv(environment));
        String chrome = System.getenv("BOSS_TEST_CHROME");
        var options = new BrowserType.LaunchOptions().setHeadless(true);
        if (chrome != null) options.setExecutablePath(Path.of(chrome));
        browser = playwright.chromium().launch(options);
    }
    @AfterAll static void shutdown() {
        if (browser != null) browser.close();
        if (playwright != null) playwright.close();
    }
    @BeforeEach void setup() { context = browser.newContext(); page = context.newPage(); }
    @AfterEach void cleanup() { context.close(); }

    void fixture(boolean popup, boolean showModal, boolean navigate, boolean showInput) {
        String target = popup ? "window.open('/chat', '_blank')" : "location.href='/chat'";
        String go = navigate ? "setTimeout(()=>{" + target + "},200)" : "";
        String modal = """
                <div id="confirm-dialog" class="greet-boss-dialog">
                  <div class="greet-boss-layer"></div><div class="greet-boss-container">
                  <div class="greet-boss-header"><h3>已向BOSS发送消息</h3></div>
                  <div class="greet-boss-body"><p class="greet-con">测试消息</p></div>
                  <div class="greet-boss-footer"><a href="javascript:;" class="default-btn cancel-btn">留在此页</a>
                    <a href="javascript:;" class="default-btn sure-btn" id="continue" onclick="document.querySelector('#confirm-dialog').remove();%s">继续沟通</a>
                  </div></div>
                </div>
                """.formatted(go);
        // 弹框确认后，原页面下方也有可见输入框；必须等新聊天页，不能使用它。
        String onclick = showModal
                ? "setTimeout(()=>{document.querySelector('#modal').innerHTML=" + quote(modal)
                    + ";document.querySelector('#old-input').style.display='block'},100)"
                : go;
        String job = "<button id='job-button' onclick=\"" + onclick.replace("&", "&amp;").replace("\"", "&quot;")
                + "\">继续沟通</button><div id='modal'></div>"
                + "<textarea class='input-area' id='old-input' style='display:none'></textarea>";
        String chat = showInput
                ? "<p>新的聊天页面</p><div id='mount'></div><script>setTimeout(()=>{document.querySelector('#mount').innerHTML=\"<textarea class='input-area' id='new-input'></textarea>\"},150)</script>"
                : "<p>聊天页还没加载出输入框</p>";
        context.route("http://getjobs.test/**", route -> route.fulfill(new Route.FulfillOptions()
                .setContentType("text/html; charset=utf-8")
                .setBody(route.request().url().endsWith("/chat") ? chat : job)));
        page.navigate("http://getjobs.test/job");
    }

    static String quote(String text) {
        return org.json.JSONObject.quote(text);
    }

    @Test void firstContactCanStillUseInlineChatWithoutNavigation() {
        page.setContent("<button id='start' onclick=\"document.querySelector('#mount').innerHTML=&#34;&lt;textarea class='input-area'&gt;&lt;/textarea&gt;&#34;\">立即沟通</button><div id='mount'></div>");
        try (var navigator = new BossChatNavigator(page)) {
            var chat = navigator.open(page.locator("#start"), false, false, null, 3_000);
            assertNotNull(chat);
            assertFalse(chat.repeat());
            assertEquals(page, chat.page());
        }
    }

    @ParameterizedTest
    @CsvSource({"false,true", "true,true", "false,false", "true,false"})
    void entersReadyChatInSameTabOrPopup(boolean popup, boolean modal) {
        fixture(popup, modal, true, true);
        try (var navigator = new BossChatNavigator(page)) {
            var chat = navigator.open(page.locator("#job-button"), true, true, null, 5_000);
            if(modal) {assertNull(chat);assertTrue(navigator.greetingConfirmed());return;}
            assertNotNull(chat);
            assertTrue(chat.repeat());
            assertEquals("http://getjobs.test/chat", chat.page().url());
            assertEquals("new-input", chat.input().getAttribute("id"));
            assertEquals(popup, chat.page() != page);
        }
        assertTrue(context.pages().isEmpty());
    }

    @Test void confirmationDoesNotChangeFirstContactIntoRepeatChat() {
        fixture(false, true, true, true);
        try (var navigator = new BossChatNavigator(page)) {
            var chat = navigator.open(page.locator("#job-button"), false, true, null, 5_000);
            assertNull(chat);
            assertEquals("http://getjobs.test/job",page.url(),"确认发送后不再进入聊天");
            assertEquals(1,page.locator("#confirm-dialog").count(),"不点击继续沟通");
            assertTrue(navigator.greetingConfirmed(), "平台已确认发送时不得再次发送本地招呼语");
        }
    }

    @Test void disabledSwitchDoesNotConfirmModal() {
        fixture(false, true, true, true);
        try (var navigator = new BossChatNavigator(page)) {
            assertNull(navigator.open(page.locator("#job-button"), true, false, null, 3_000));
            assertEquals(0, page.locator("#confirm-dialog").count());
            assertEquals("http://getjobs.test/job", page.url());
        }
    }
    @Test void stopOrFailedPersistencePreventsContactClick() {
        page.setContent("<button id='start' onclick='window.contacted=true'>立即沟通</button>");
        var reservations=new java.util.concurrent.atomic.AtomicInteger();
        try(var navigator=new BossChatNavigator(page,false)) {
            assertNull(navigator.open(page.locator("#start"),false,false,()->true,500,()->{reservations.incrementAndGet();return true;}));
            assertEquals(0,reservations.get());
            assertNull(navigator.open(page.locator("#start"),false,false,()->false,500,()->false));
            assertNotEquals(true,page.evaluate("() => window.contacted===true"));
        }
    }

    @Test void existingChatMustLeaveJobPageEvenIfAnInputIsVisible() {
        page.setContent("<button id='start'>继续沟通</button><textarea class='input-area'></textarea>");
        try (var navigator = new BossChatNavigator(page)) {
            assertNull(navigator.open(page.locator("#start"), true, true, null, 400));
        }
    }

    @Test void stopsLookingForModalAfterOneSecond() {
        page.setContent("""
                <button id="start" onclick="setTimeout(()=>{document.querySelector('#mount').innerHTML=
                '<div class=greet-boss-dialog><div class=greet-boss-footer><a class=sure-btn onclick=window.confirmClicked=true>继续沟通</a></div></div>'},1400)">立即沟通</button>
                <div id="mount"></div>
                """);
        try (var navigator = new BossChatNavigator(page)) {
            assertNull(navigator.open(page.locator("#start"), false, true, null, 2_100));
            assertEquals(1, page.locator(".greet-boss-dialog").count());
            assertNotEquals(true, page.evaluate("() => window.confirmClicked === true"));
        }
    }

    @Test void slowChatInputCanLoadAfterModalDetectionWindowEnds() {
        context.route("http://getjobs.test/slow-chat", route -> route.fulfill(new Route.FulfillOptions()
                .setContentType("text/html")
                .setBody("<div id='mount'></div><script>setTimeout(()=>{document.querySelector('#mount').innerHTML=\"<textarea class='input-area'></textarea>\"},1400)</script>")));
        page.setContent("<button id='start' onclick=\"location.href='http://getjobs.test/slow-chat'\">继续沟通</button>");
        try (var navigator = new BossChatNavigator(page)) {
            assertNotNull(navigator.open(page.locator("#start"), true, true, null, 3_000));
        }
    }

    @Test void doesNotUseOldInputWhenNavigationFails() {
        fixture(false, true, false, true);
        try (var navigator = new BossChatNavigator(page)) {
            assertNull(navigator.open(page.locator("#job-button"), true, true, null, 800));
        }
    }

    @Test void noInputOrStopDoesNotReturnReadyChat() {
        fixture(true, true, true, false);
        try (var navigator = new BossChatNavigator(page)) {
            assertNull(navigator.open(page.locator("#job-button"), true, true, null, 1_000));
        }
        assertTrue(context.pages().isEmpty());
        page = context.newPage();
        fixture(false, true, true, true);
        try (var navigator = new BossChatNavigator(page)) {
            assertNull(navigator.open(page.locator("#job-button"), true, true, () -> true, 1_000));
        }
    }

    @Test void textReceiptRequiresAnOwnMatchingMessageAndExplicitDeliveryStatus() {
        page.setContent("""
                <div class="chat-message"><ul class="im-list">
                <li class="message-item item-friend"><div class="message-content">招呼</div><span class="message-status">已读</span></li>
                <li class="message-item item-myself"><div class="message-content">其他内容</div><span class="message-status">送达</span></li>
                <li class="message-item item-myself"><div class="message-content">招呼</div><span class="message-status">发送中</span></li>
                </ul></div>
                """);
        var before = Boss.readOwnTextMessageState(page, "招呼");
        assertTrue(before.getBoolean("historyReady"));
        assertEquals(2, before.getInt("ownCount"));
        assertEquals(1, before.getInt("matchingCount"));
        assertEquals(0, before.getInt("confirmedCount"));
        page.locator(".im-list").evaluate("el => el.insertAdjacentHTML('beforeend', '<li class=\"message-item item-myself\"><div class=\"message-content\">招呼</div><span class=\"message-status\">送达</span></li>')");
        var after = Boss.readOwnTextMessageState(page, "招呼");
        assertEquals(2, after.getInt("matchingCount"));
        assertEquals(1, after.getInt("confirmedCount"));
    }

    @Test void loadingHistoryMustNotBeMistakenForAnEmptyConversation() {
        page.setContent("<div class='chat-message'><div class='loading'>加载中</div><ul class='im-list'></ul></div>");
        assertFalse(Boss.readOwnTextMessageState(page, "招呼").getBoolean("historyReady"));
    }

    @Test void closingNavigatorKeepsTheReusableDetailPageAndClosesOnlyPopups() {
        fixture(true, false, true, true);
        try (var navigator = new BossChatNavigator(page, false)) {
            assertNotNull(navigator.open(page.locator("#job-button"), true, true, null, 4_000));
        }
        assertFalse(page.isClosed());
        assertEquals(List.of(page), context.pages());
    }

    @Test void persistentBackgroundProfileRetainsLoginStorageAfterRestart(@org.junit.jupiter.api.io.TempDir Path profile) {
        var options = new BrowserType.LaunchPersistentContextOptions().setHeadless(true);
        String chrome = System.getenv("BOSS_TEST_CHROME");
        if (chrome != null) options.setExecutablePath(Path.of(chrome));
        try (var first = playwright.chromium().launchPersistentContext(profile, options)) {
            first.addCookies(List.of(new com.microsoft.playwright.options.Cookie("session_fixture", "test-only")
                    .setDomain("getjobs.test").setPath("/").setExpires(System.currentTimeMillis() / 1000.0 + 3600)));
            first.route("https://getjobs.test/**", route -> route.fulfill(new Route.FulfillOptions().setBody("<p>本地测试</p>")));
            Page fixture = first.newPage();
            fixture.navigate("https://getjobs.test/");
            fixture.evaluate("() => localStorage.setItem('fixture', 'saved')");
        }
        try (var second = playwright.chromium().launchPersistentContext(profile, options)) {
            assertTrue(second.cookies("https://getjobs.test").stream().anyMatch(cookie -> cookie.name.equals("session_fixture") && cookie.value.equals("test-only")));
            second.route("https://getjobs.test/**", route -> route.fulfill(new Route.FulfillOptions().setBody("<p>本地测试</p>")));
            Page fixture = second.newPage();
            fixture.navigate("https://getjobs.test/");
            assertEquals("saved", fixture.evaluate("() => localStorage.getItem('fixture')"));
        }
    }
}
