package com.getjobs.application.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.getjobs.application.entity.BossJobDataEntity;
import com.getjobs.application.mapper.BossJobDataMapper;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

import static org.junit.jupiter.api.Assertions.*;

class BossDeliveryQueueTest {
    @Test void deletingInventoryRetainsHistoryAndDailyQuotaThenResearchedJobsCannotBeClaimed() throws Exception {
        var quota=new BossDailyQuota(source);quota.initialize();
        String token=quota.reserve("sent");quota.complete(token,true);
        service.initializeContactHistory();
        assertEquals(3,service.deleteJobInventory(null));
        try(var c=source.getConnection();var s=c.createStatement()) {
            s.execute("INSERT INTO boss_data(encrypt_id,encrypt_user_id,delivery_status) VALUES ('sent','hr2','未投递'),('new','hr2','未投递'),('fresh','hr-new','未投递')");
        }
        assertEquals(1,quota.snapshot().used());
        assertFalse(service.tryClaimPendingBossJob("sent"));assertFalse(service.tryClaimPendingBossJob("new"));
        assertTrue(service.tryClaimPendingBossJob("fresh"));
        var mapper=mock(BossJobDataMapper.class);
        var searchService=new BossService(null,null,null,null,mapper,source);
        var rediscovered=new BossJobDataEntity();rediscovered.setEncryptId("sent");rediscovered.setEncryptUserId("hr2");rediscovered.setDeliveryStatus("未投递");
        searchService.insertBossJob(rediscovered);
        assertEquals("已投递",rediscovered.getDeliveryStatus(),"重新入库直接恢复已确认结果");
        verify(mapper).insert(rediscovered);
    }
    @TempDir Path directory;
    SQLiteDataSource source;
    BossService service;

    @BeforeEach
    void database() throws Exception {
        source = new SQLiteDataSource();
        source.setUrl("jdbc:sqlite:" + directory.resolve("jobs.db"));
        service = new BossService(null, null, null, null, null, source);
        try (var connection = source.getConnection(); var sql = connection.createStatement()) {
            sql.execute("CREATE TABLE boss_data (id INTEGER PRIMARY KEY, encrypt_id TEXT, encrypt_user_id TEXT, company_name TEXT, job_name TEXT, salary TEXT, location TEXT, experience TEXT, degree TEXT, hr_name TEXT, hr_position TEXT, hr_active_status TEXT, job_description TEXT, job_url TEXT, delivery_status TEXT, updated_at TEXT, created_at TEXT, industry TEXT)");
            sql.execute("INSERT INTO boss_data (encrypt_id, encrypt_user_id, company_name, job_name, salary, location, job_description, delivery_status) VALUES ('pending', 'hr1', '公司', '嵌入式工程师', '8-12K', '深圳', '已有采集正文', '未投递'), ('sent', 'hr2', '公司', 'FAE', '8-10K', '深圳', '正文', '已投递'), ('filtered', 'hr3', '公司', '岗位', '3-5K', '深圳', '正文', '已过滤')");
        }
    }

    @Test
    void collectedRowsRemainEligibleUntilAContactAttempt() {
        var pending = service.getPendingCollectedJobs();
        assertEquals(1, pending.size());
        assertEquals("已有采集正文", pending.get(0).getJobDescription());
        assertTrue(service.tryClaimPendingBossJob("pending"));
        assertFalse(service.tryClaimPendingBossJob("pending"));
        service.finishBossJobClaim("pending", false);
        assertTrue(service.tryClaimPendingBossJob("pending"), "未发起沟通就停止的岗位仍可投递");
        service.finishBossJobClaim("pending", true);
        assertFalse(service.tryClaimPendingBossJob("pending"), "结果不明时也不能自动重复联系");
        assertTrue(service.getPendingCollectedJobs().isEmpty());
    }

    @Test
    void alreadyContactedJobCannotBeClaimedThroughAnotherRecruiter() throws Exception {
        try (var connection = source.getConnection(); var sql = connection.createStatement()) {
            sql.execute("INSERT INTO boss_data (encrypt_id, encrypt_user_id, delivery_status) VALUES ('sent', 'another-hr', '未投递')");
        }
        assertFalse(service.tryClaimPendingBossJob("sent"));
        assertFalse(service.tryClaimPendingBossJob("filtered"));
        assertFalse(service.tryClaimPendingBossJob("missing"));
        assertFalse(service.tryClaimPendingBossJob("pending' OR 1=1 --"));
        assertEquals(1, service.getPendingCollectedJobs().size());
    }

    @Test
    void concurrentStartsCanClaimAJobOnlyOnce() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        var first = CompletableFuture.supplyAsync(() -> claimAfter(start));
        var second = CompletableFuture.supplyAsync(() -> claimAfter(start));
        start.countDown();
        assertNotEquals(first.get(3, TimeUnit.SECONDS), second.get(3, TimeUnit.SECONDS));
    }

    private boolean claimAfter(CountDownLatch start) {
        try { start.await(); return service.tryClaimPendingBossJob("pending"); }
        catch (InterruptedException error) { throw new AssertionError(error); }
    }

    @Test
    void sameRecruiterAcrossDifferentJobsIsProtectedBeforeOpeningDetails() throws Exception {
        try (var connection = source.getConnection(); var sql = connection.createStatement()) {
            sql.execute("INSERT INTO boss_data (encrypt_id,encrypt_user_id,delivery_status) VALUES ('another-job','hr2','未投递')");
        }
        assertFalse(service.tryClaimPendingBossJob("another-job"));
        assertEquals(List.of("pending"), service.getPendingCollectedJobs().stream().map(BossJobDataEntity::getEncryptId).toList());
    }

    @Test
    void simultaneousDifferentJobsCannotContactTheSameRecruiterTwice() throws Exception {
        try (var connection = source.getConnection(); var sql = connection.createStatement()) {
            sql.execute("INSERT INTO boss_data (encrypt_id,encrypt_user_id,delivery_status) VALUES ('same-hr-job','hr1','未投递')");
        }
        assertTrue(service.tryClaimPendingBossJob("pending"));
        assertFalse(service.tryClaimPendingBossJob("same-hr-job"));
        service.finishBossJobClaim("pending", false);
        assertTrue(service.tryClaimPendingBossJob("same-hr-job"), "未产生任何联系时应释放HR认领");
    }

    @Test
    void statisticsAccountForEveryProtectedStateWithAndWithoutFilters() throws Exception {
        try (var connection = source.getConnection(); var sql = connection.createStatement()) {
            sql.execute("INSERT INTO boss_data (encrypt_id,delivery_status) VALUES ('uncertain','结果待确认'),('chat','已沟通'),('claim','投递中')");
        }
        var mapper = mock(BossJobDataMapper.class);
        var records = List.of("未投递", "已投递", "已过滤", "结果待确认", "已沟通", "投递中").stream().map(state -> {
            var record = new BossJobDataEntity(); record.setDeliveryStatus(state); return record;
        }).toList();
        when(mapper.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(records);
        var filteredService = new BossService(null, null, null, null, mapper, source);
        for (var stats : List.of(service.getBossStats(), filteredService.getBossStats(null,null,null,null,null,null,null,false))) {
            var kpi = new ObjectMapper().valueToTree(stats.kpi);
            for (String state : List.of("delivered", "pending", "filtered", "awaitingConfirmation", "contacted", "inProgress")) {
                assertEquals(1, kpi.path(state).asLong(), state + "不可从统计中消失");
            }
        }
    }
}
