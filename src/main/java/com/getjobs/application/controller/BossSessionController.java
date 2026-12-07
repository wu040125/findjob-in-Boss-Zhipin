package com.getjobs.application.controller;

import com.getjobs.worker.manager.PlaywrightManager;
import com.getjobs.worker.service.BossJobService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

/** 会话连接操作全部显式触发；GET 只返回缓存，不探测招聘站点。 */
@RestController
@RequestMapping("/api/boss/session")
@RequiredArgsConstructor
public class BossSessionController {
    private final PlaywrightManager manager;
    private final BossJobService jobs;

    @GetMapping public Map<String, Object> status() { return manager.getBossSessionStatus(); }
    @PostMapping("/login") public ResponseEntity<?> login() { return change(manager::openBossLoginWindow); }
    @PostMapping("/background") public ResponseEntity<?> background() { return change(manager::connectBossBackground); }
    @PostMapping("/close") public ResponseEntity<?> close() { return change(manager::closeBossSession); }

    @PostMapping("/check") public ResponseEntity<?> check() {return change(manager::checkBossLogin);}

    private ResponseEntity<?> change(Runnable action) {
        synchronized(jobs) {
        if (jobs.isRunning() || jobs.isApplicationClosing() || manager.isPlaywrightBusy()) {
            return ResponseEntity.status(409).body(Map.of("message", "当前任务尚未退出，请先停止并等待结束"));
        }
        try {
            action.run();
            return ResponseEntity.ok(manager.getBossSessionStatus());
        } catch (RuntimeException error) {
            return ResponseEntity.status(503).body(Map.of("message", "浏览器连接失败，请检查本机日志或工具浏览器目录是否被占用"));
        }
        }
    }
}
