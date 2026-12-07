package com.getjobs.application.controller;

import com.getjobs.application.service.BossService;
import com.getjobs.worker.manager.PlaywrightManager;
import com.getjobs.worker.service.BossJobService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import java.util.Map;
import java.util.function.Supplier;

/** 本地岗位明细操作；查看始终复用工具登录上下文，清理保留联系台账。 */
@RestController @RequestMapping("/api/boss/jobs") @RequiredArgsConstructor
public class BossJobsController {
    private final BossService data;
    private final BossJobService jobs;
    private final PlaywrightManager browser;
    @PostMapping("/{id}/view") public ResponseEntity<?> view(@PathVariable long id) {
        return idle(() -> {
            var saved=data.savedJob(id);
            if(saved==null)return ResponseEntity.status(404).body(Map.of("message","本地岗位不存在，请刷新列表"));
            String key=saved.getEncryptId();
            if(key==null||!key.matches("[A-Za-z0-9_-]{1,150}"))return ResponseEntity.badRequest().body(Map.of("message","岗位链接无效"));
            browser.openSavedBossJob(key);
            return ResponseEntity.ok(Map.of("message","已用工具登录会话打开岗位"));
        });
    }
    @DeleteMapping("/{id}") public ResponseEntity<?> delete(@PathVariable long id) {return idle(() -> removed(id));}
    @DeleteMapping public ResponseEntity<?> clear() {return idle(() -> removed(null));}
    @GetMapping("/history") public Map<String,Object> history() {return Map.of("count",data.contactHistoryCount());}
    private ResponseEntity<?> removed(Long id) {
        int count=data.deleteJobInventory(id);
        return ResponseEntity.ok(Map.of("deleted",count,"message","岗位明细已删除；联系历史和每日额度保留"));
    }
    private ResponseEntity<?> idle(Supplier<ResponseEntity<?>> action) {
        synchronized(jobs) {
            if(jobs.isRunning()||jobs.isApplicationClosing()||browser.isPlaywrightBusy())
                return ResponseEntity.status(409).body(Map.of("message","请先停止任务并等待退出，再查看或清理岗位"));
            try {return action.get();}
            catch(RuntimeException e){return ResponseEntity.status(503).body(Map.of("message","操作未完成，请查看本机日志；未自动投递"));}
        }
    }
}
