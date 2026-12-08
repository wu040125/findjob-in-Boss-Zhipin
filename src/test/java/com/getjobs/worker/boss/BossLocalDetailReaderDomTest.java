package com.getjobs.worker.boss;

import com.microsoft.playwright.*;
import org.json.JSONObject;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

/** 本地路由模拟，无真实账号、招聘请求或沟通动作。 */
@EnabledIfEnvironmentVariable(named="BOSS_CHAT_DOM_TEST", matches="true")
class BossLocalDetailReaderDomTest {
    static Playwright driver;
    static Browser browser;
    BrowserContext context;
    Page page;
    static final String URL="https://www.zhipin.com/job_detail/fixture.html";
    static final String HTML="""
        <div class="info-primary"><h1>测试工程师</h1><span class="salary">8-12K</span>
        <p><a class="text-city">测试城市</a><span class="text-experiece">1-3年</span><span class="text-degree">本科</span></p></div>
        <div class="sider-company"><div class="company-info"><a title="测试科技">测试科技</a></div>
        <p><i class="icon-stage"></i>不需要融资</p><p><i class="icon-scale"></i>20-99人</p>
        <p><i class="icon-industry"></i><a>电子硬件</a></p></div>
        <div class="boss-info-attr">测试科技<em>·</em>招聘经理</div><span class="boss-active-time">今日活跃</span>
        """;
    @BeforeAll static void launch() {
        driver=Playwright.create();
        browser=driver.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true)
            .setExecutablePath(Path.of(System.getenv("BOSS_TEST_CHROME"))));
    }
    @AfterAll static void close() {if(browser!=null)browser.close();if(driver!=null)driver.close();}
    @BeforeEach void setup(){context=browser.newContext();page=context.newPage();}
    @AfterEach void cleanup(){context.close();}
    void fixture(String html){context.route("**/*",r->r.fulfill(new Route.FulfillOptions().setContentType("text/html; charset=utf-8").setBody(html)));}
    @Test void renderedHtmlWithoutAnyDetailApiIsUsable() {
        fixture(HTML);
        var data=new JSONObject(BossLocalDetailReader.open(page,URL,"fixture",()->false)).getJSONObject("zpData");
        assertEquals("8-12K",data.getJSONObject("jobInfo").getString("salaryDesc"));
        assertEquals("测试城市",data.getJSONObject("jobInfo").getString("locationName"));
        assertEquals("1-3年",data.getJSONObject("jobInfo").getString("experienceName"));
        assertEquals("本科",data.getJSONObject("jobInfo").getString("degreeName"));
        assertEquals("20-99人",data.getJSONObject("brandComInfo").getString("scaleName"));
        assertEquals("招聘经理",data.getJSONObject("bossInfo").getString("title"));
        assertFalse(data.getJSONObject("jobInfo").has("jobTypeName"),"页面不含职位类型，不能推测全职");
    }
    @Test void apiOnlyPageRemainsSupportedAndForeignJobsResponseIsIgnored() {
        context.route("**/*",r->{
            if(r.request().url().contains("detail.json"))r.fulfill(new Route.FulfillOptions().setContentType("application/json")
                .setBody("{\"zpData\":{\"jobInfo\":{\"encryptId\":\"fixture\",\"salaryDesc\":\"9-13K\"}}}"));
            else r.fulfill(new Route.FulfillOptions().setContentType("text/html").setBody("<script>fetch('/wapi/zpgeek/job/detail.json')</script>"));
        });
        assertTrue(BossLocalDetailReader.open(page,URL,"fixture",()->false).contains("9-13K"));
        assertNull(BossLocalDetailReader.open(page,URL,"another",()->false,500));
    }
    @Test void emptyOrWrongPageNeverBecomesAJob() {
        fixture("<h1>站点提示</h1>");
        assertNull(BossLocalDetailReader.open(page,URL,"fixture",()->false,300));
        fixture(HTML);
        assertNull(BossLocalDetailReader.open(page,URL,"another",()->false,300));
    }
    @Test void stoppedReadDoesNotNavigateAndVerificationStopsTheTask() {
        fixture(HTML);
        assertNull(BossLocalDetailReader.open(page,URL,"fixture",()->true));
        assertEquals("about:blank",page.url());
        context.unroute("**/*");
        context.route("**/*",r->r.fulfill(new Route.FulfillOptions().setStatus(302)
            .setHeaders(java.util.Map.of("Location","https://www.zhipin.com/web/passport/zp/verify.html"))));
        context.route("**/verify.html",r->r.fulfill(new Route.FulfillOptions().setBody("安全验证")));
        assertThrows(IllegalStateException.class,()->BossLocalDetailReader.open(page,URL,"fixture",()->false));
    }
}
