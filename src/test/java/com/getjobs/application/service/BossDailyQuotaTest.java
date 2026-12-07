package com.getjobs.application.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;
import java.nio.file.Path;
import java.time.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class BossDailyQuotaTest {
    @Test void editableLimitPersistsAndLoweringItDoesNotEraseUsage() {
        var instant=Instant.parse("2026-12-07T02:00:00Z");var quota=quota(instant);
        quota.setDailyLimit(3);
        assertNotNull(quota.reserve("a"));assertNotNull(quota.reserve("b"));assertNotNull(quota.reserve("c"));assertNull(quota.reserve("d"));
        assertEquals(3,quota(instant).snapshot().limit());
        quota.setDailyLimit(1);assertEquals(3,quota.snapshot().used());assertEquals(0,quota.snapshot().remaining());
        quota.setDailyLimit(5);assertEquals(2,quota.snapshot().remaining());assertNotNull(quota.reserve("d"));
        assertThrows(IllegalArgumentException.class,()->quota.setDailyLimit(0));
    }
    @TempDir Path directory;
    BossDailyQuota quota(Instant now) {
        var source = new SQLiteDataSource();
        source.setUrl("jdbc:sqlite:" + directory.resolve("quota.db"));
        var quota = new BossDailyQuota(source, Clock.fixed(now, ZoneOffset.UTC));
        quota.initialize();
        return quota;
    }
    @Test void restartCannotResetOneAccountsDailyLimitAndUnknownAttemptsCount() {
        var now = Instant.parse("2026-12-01T02:00:00Z");
        var quota = quota(now);
        for (int i=0; i<120; i++) assertNotNull(quota.reserve("job-"+i));
        assertNull(quota.reserve("overflow"));
        assertEquals(120, quota(now).snapshot().used());
        assertEquals(0, quota(now).snapshot().remaining());
    }
    @Test void quotaDayIsShanghaiCalendarDayRatherThanProcessTimezone() {
        var first = quota(Instant.parse("2026-12-01T15:59:59Z"));
        assertNotNull(first.reserve("yesterday"));
        assertEquals(1, first.snapshot().used());
        var next = quota(Instant.parse("2026-12-01T16:00:00Z"));
        assertEquals("2026-12-02", next.snapshot().day());
        assertEquals(0, next.snapshot().used());
        assertNull(next.reserve("yesterday"), "同一岗位的未知结果跨日也不自动重复");
    }
    @Test void lastSlotIsAtomicAndReceiptCanBeConfirmedWithoutIncreasingUsage() throws Exception {
        var quota = quota(Instant.parse("2026-12-01T02:00:00Z"));
        quota.recordExternalUsed(119);
        var gate = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> { gate.await(); return quota.reserve("a"); });
            var b = pool.submit(() -> { gate.await(); return quota.reserve("b"); });
            gate.countDown();
            var x=a.get(5, TimeUnit.SECONDS); var y=b.get(5, TimeUnit.SECONDS);
            assertNotEquals(x == null, y == null);
            quota.complete(x == null ? y : x, true);
        }
        assertEquals(120, quota.snapshot().used());
        assertEquals(1, quota.snapshot().confirmed());
        assertThrows(IllegalArgumentException.class, () -> quota.recordExternalUsed(118));
    }
}
