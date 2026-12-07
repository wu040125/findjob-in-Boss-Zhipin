package com.getjobs.worker.boss;

import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;

class BossSessionStateTest {
    final AtomicLong now = new AtomicLong(1_000_000);
    final BossSessionState session = new BossSessionState(now::get);
    @Test void activeTaskDoesNotTurnHealthySessionIntoLoginPendingButRejectionStillStopsIt() {
        session.observe("https://www.zhipin.com/web/geek/jobs",true,false,false,true);
        session.taskActive(true);now.addAndGet(121_000);
        assertTrue(session.snapshot().canStart());
        session.observe("https://www.zhipin.com/web/geek/jobs",false,false,false,true);
        assertEquals("READY",session.snapshot().state(),"任务中导航暂时没有头像不等于退出登录");
        session.httpStatus("https://www.zhipin.com/wapi/zpgeek/job/list.json",401);
        assertTrue(session.blocked());assertFalse(session.snapshot().canStart());
    }

    @Test void storedCookiesAloneDoNotProveLogin() {
        session.observe("https://www.zhipin.com/web/geek/jobs", false, false, false, true);
        assertEquals("UNKNOWN", session.snapshot().state());
        assertFalse(session.snapshot().canStart());
        assertTrue(session.snapshot().storedSession());
    }
    @Test void visibleAuthenticatedPagePermitsStartButEvidenceExpires() {
        session.observe("https://www.zhipin.com/web/geek/jobs", true, false, false, true);
        assertTrue(session.snapshot().canStart());
        now.addAndGet(121_000);
        assertFalse(session.snapshot().canStart());
        assertEquals("UNKNOWN", session.snapshot().state());
    }
    @Test void explicitLogoutImmediatelyRevokesTheCachedLogin() {
        session.observe("https://www.zhipin.com/web/geek/jobs", true, false, false, true);
        session.observe("https://www.zhipin.com/web/user/", false, true, false, true);
        assertEquals("LOGIN_REQUIRED", session.snapshot().state());
        assertFalse(session.snapshot().canStart());
    }
    @Test void verificationOverridesCookiesAndVisibleNavigation() {
        session.observe("https://www.zhipin.com/web/common/security-check", true, false, false, true);
        assertEquals("VERIFICATION_REQUIRED", session.snapshot().state());
        assertTrue(session.blocked());
    }
    @Test void passportVerificationPageCannotBeMistakenForLoggedInNavigation() {
        session.observe("https://www.zhipin.com/web/passport/zp/verify.html?callbackUrl=jobs", true, false, false, true);
        assertEquals("VERIFICATION_REQUIRED", session.snapshot().state());
        assertFalse(session.snapshot().canStart());
    }
    @Test void rateLimitCannotBeClearedByAnotherSuccessfulDomProbe() {
        session.httpStatus("https://www.zhipin.com/wapi/zpgeek/job/list.json", 429);
        session.observe("https://www.zhipin.com/web/geek/jobs", true, false, false, true);
        assertEquals("RATE_LIMITED", session.snapshot().state());
        assertTrue(session.snapshot().retryAfter() > now.get());
        now.addAndGet(30 * 60_000 + 1);
        session.observe("https://www.zhipin.com/web/geek/jobs", true, false, false, true);
        assertTrue(session.snapshot().canStart());
    }
    @Test void unrelatedStaticResourcesCannotInvalidateTheSession() {
        session.observe("https://www.zhipin.com/web/geek/jobs", true, false, false, true);
        session.httpStatus("https://static.zhipin.com/logo.png", 403);
        session.httpStatus("https://example.test/wapi/zpgeek/list.json", 401);
        assertTrue(session.snapshot().canStart());
    }
    @Test void businessUnauthorizedResponseStopsWorkWithoutAnotherRequest() {
        session.httpStatus("https://www.zhipin.com/wapi/zpgeek/job/list.json", 401);
        assertEquals("LOGIN_REQUIRED", session.snapshot().state());
        assertTrue(session.blocked());
    }
    @Test void staleDomCannotUndoAnExplicitServerRejection() {
        session.observe("https://www.zhipin.com/web/geek/jobs", true, false, false, true);
        session.httpStatus("https://www.zhipin.com/wapi/zpgeek/job/list.json", 401);
        session.observe("https://www.zhipin.com/web/geek/jobs", true, false, false, true);
        assertFalse(session.snapshot().canStart(), "旧头像仍显示不代表服务器已恢复登录");
    }
    @Test void loginTextOnAnUnrelatedDomainCannotAuthenticate() {
        session.observe("https://example.test/?next=zhipin.com", true, false, false, true);
        assertFalse(session.snapshot().canStart());
    }
}
