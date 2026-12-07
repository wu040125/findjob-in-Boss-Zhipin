package com.getjobs.application.service;

import com.getjobs.application.entity.*;
import com.getjobs.worker.boss.BossTaskMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BossWorkflowTest {
    @TempDir Path folder;
    @Test void confirmedModesCanBeReadOnBackgroundThreadsWithoutOptionalDateModules() throws Exception {
        var source=new SQLiteDataSource();source.setUrl("jdbc:sqlite:"+folder.resolve("async-workflow.db"));
        var bosses=mock(BossService.class);
        var config=new BossConfigEntity();config.setKeywords("FAE");config.setCityCode("深圳");config.setExpectedSalaryMin(7);
        config.setCreatedAt(LocalDateTime.of(2026,12,3,20,0));config.setUpdatedAt(config.getCreatedAt());
        when(bosses.getFirstConfig()).thenReturn(config);when(bosses.getAllBlacklist()).thenReturn(List.of());
        when(bosses.parseListString("FAE")).thenReturn(List.of("FAE"));
        var workflow=new BossWorkflow(source,bosses);workflow.initialize();workflow.confirm();
        String confirmedFingerprint=BossWorkflow.fingerprint(config,List.of());
        for(var mode:BossTaskMode.values()) {
            workflow.mode(mode);
            var result=CompletableFuture.supplyAsync(()->{
                var worker=Thread.currentThread();var original=worker.getContextClassLoader();
                try {
                    worker.setContextClassLoader(ClassLoader.getPlatformClassLoader());
                    assertEquals(confirmedFingerprint,BossWorkflow.fingerprint(config,List.of()),"摘要不能依赖执行线程的模块发现");
                    return workflow.settings();
                } finally { worker.setContextClassLoader(original); }
            }).get(5,TimeUnit.SECONDS);
            assertEquals(new BossWorkflow.Settings(mode,true),result,"模式切换不能破坏已有条件确认");
        }
    }
    @Test void confirmationSurvivesRestartButChangingRulesOrExclusionsInvalidatesIt() {
        var source=new SQLiteDataSource();source.setUrl("jdbc:sqlite:"+folder.resolve("workflow.db"));
        var bosses=mock(BossService.class);
        var config=new BossConfigEntity();config.setKeywords("嵌入式");config.setCityCode("深圳");config.setExpectedSalaryMin(7);
        config.setCreatedAt(LocalDateTime.of(2026,12,1,1,0));config.setUpdatedAt(LocalDateTime.of(2026,12,1,1,0));
        when(bosses.getFirstConfig()).thenReturn(config);when(bosses.parseListString("嵌入式")).thenReturn(List.of("嵌入式"));
        when(bosses.getAllBlacklist()).thenReturn(List.of());
        var workflow=new BossWorkflow(source,bosses);workflow.initialize();
        assertFalse(workflow.settings().requirementsConfirmed());
        workflow.confirm();workflow.mode(BossTaskMode.LOCAL_APPLY);
        var restarted=new BossWorkflow(source,bosses);
        assertTrue(restarted.settings().requirementsConfirmed());assertEquals(BossTaskMode.LOCAL_APPLY,restarted.settings().mode());
        config.setUpdatedAt(config.getUpdatedAt().plusMinutes(1));assertTrue(workflow.settings().requirementsConfirmed());
        config.setExpectedSalaryMin(8);assertFalse(workflow.settings().requirementsConfirmed());
        workflow.confirm();var excluded=new BlacklistEntity();excluded.setType("company");excluded.setValue("外包");
        when(bosses.getAllBlacklist()).thenReturn(List.of(excluded));assertFalse(workflow.settings().requirementsConfirmed());
    }
}
