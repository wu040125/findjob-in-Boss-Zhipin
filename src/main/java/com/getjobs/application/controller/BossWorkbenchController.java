package com.getjobs.application.controller;

import com.getjobs.application.service.*;
import com.getjobs.worker.boss.BossTaskMode;
import com.getjobs.worker.manager.PlaywrightManager;
import com.getjobs.worker.service.BossJobService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.Map;

@RestController @RequestMapping("/api/boss/workbench") @RequiredArgsConstructor
public class BossWorkbenchController {
    private final BossWorkflow workflow;
    private final BossDailyQuota quota;
    private final BossJobService jobs;
    private final PlaywrightManager browser;
    @GetMapping public Map<String,Object> snapshot() {
        return Map.of("settings",workflow.settings(),"quota",quota.snapshot(),"task",jobs.getStatus(),"session",browser.getBossSessionStatus());
    }
    public record ModeRequest(BossTaskMode mode) {}
    @PutMapping("/mode") public BossWorkflow.Settings mode(@RequestBody ModeRequest request) {
        idle(); workflow.mode(request.mode()); return workflow.settings();
    }
    @PostMapping("/confirm-requirements") public BossWorkflow.Settings confirm() {
        idle(); workflow.confirm(); return workflow.settings();
    }
    public record ExternalUsage(int used) {}
    @PutMapping("/external-usage") public BossDailyQuota.Snapshot external(@RequestBody ExternalUsage usage) {
        idle(); quota.recordExternalUsed(usage.used()); return quota.snapshot();
    }
    private void idle() { if(jobs.isRunning()) throw new ResponseStatusException(HttpStatus.CONFLICT,"请先停止任务并等待退出"); }
    @ExceptionHandler(IllegalArgumentException.class) @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String,String> invalid(IllegalArgumentException e) { return Map.of("message",e.getMessage()==null?"参数不完整":e.getMessage()); }
}
