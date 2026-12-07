package com.getjobs.application.controller;

import com.getjobs.worker.manager.PlaywrightManager;
import com.getjobs.worker.service.BossJobService;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** 供本机启动器管理真实进程，停止口令只写本机文件，不返回到网页。 */
@RestController @RequestMapping("/api/app") @RequiredArgsConstructor
public class ApplicationRuntimeController {
    private final BossJobService jobs;
    private final PlaywrightManager browser;
    private final ConfigurableApplicationContext application;
    private final AtomicBoolean stopping=new AtomicBoolean();
    private String token;
    private volatile String message="程序已开启";
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private org.springframework.boot.info.BuildProperties buildProperties;
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private com.getjobs.application.service.BossDailyQuota quota;
    @org.springframework.beans.factory.annotation.Value("${boss.install-id:}")
    private String installationId="";
    @PostConstruct public void initialize() throws Exception {
        token=UUID.randomUUID().toString()+UUID.randomUUID();
        Path file=Path.of(".local-runtime","launcher-token");
        Files.createDirectories(file.getParent()); Files.writeString(file,token,StandardCharsets.UTF_8);
    }
    @GetMapping("/status") public Map<String,Object> status() {
        return Map.of("application","boss-workbench","version",buildProperties==null?"dev":buildProperties.getVersion(),"installationId",installationId,"pid",ProcessHandle.current().pid(),"state",stopping.get()?"STOPPING":"ONLINE","message",message);
    }
    @GetMapping("/settings") public Map<String,Object> settings() {
        return Map.of("dailyLimit",quota.dailyLimit(),"taskRunning",jobs.isRunning());
    }
    public record LimitRequest(int dailyLimit) {}
    @PutMapping("/settings") public ResponseEntity<?> settings(@RequestHeader(value="X-Launcher-Token",defaultValue="") String supplied,
            HttpServletRequest request,@RequestBody LimitRequest body) {
        if(!localLauncher(supplied,request))return ResponseEntity.status(403).body(Map.of("message","仅允许本机启动器修改设置"));
        synchronized(jobs) {
            if(jobs.isRunning()||jobs.isApplicationClosing())return ResponseEntity.status(409).body(Map.of("message","请先停止任务，再调整上限"));
            try {quota.setDailyLimit(body.dailyLimit());return ResponseEntity.ok(settings());}
            catch(IllegalArgumentException e){return ResponseEntity.badRequest().body(Map.of("message",e.getMessage()));}
        }
    }
    private boolean localLauncher(String supplied,HttpServletRequest request) {
        return Set.of("127.0.0.1","::1","0:0:0:0:0:0:0:1").contains(request.getRemoteAddr())&&request.getHeader("Origin")==null
            &&MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8),supplied.getBytes(StandardCharsets.UTF_8));
    }
    @PostMapping("/shutdown") public ResponseEntity<?> shutdown(@RequestHeader(value="X-Launcher-Token",defaultValue="") String supplied,HttpServletRequest request) {
        if (!Set.of("127.0.0.1","::1","0:0:0:0:0:0:0:1").contains(request.getRemoteAddr())
                || request.getHeader("Origin")!=null
                || !MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8),supplied.getBytes(StandardCharsets.UTF_8)))
            return ResponseEntity.status(403).body(Map.of("message","仅允许本机启动器关闭程序"));
        if(stopping.compareAndSet(false,true)) {
            jobs.beginShutdown(); message="正在停止任务并保存登录，请等待进程退出";
            Thread shutdown=new Thread(() -> {
                try {
                    while(jobs.isRunning()) Thread.sleep(200);
                    browser.closeBossSession();
                    Thread.sleep(300);
                    application.close();
                } catch(Exception e) { message="关闭未完成，请检查日志；任务停止请求已保留"; stopping.set(false); }
            },"boss-workbench-shutdown");
            shutdown.start();
        }
        return ResponseEntity.accepted().body(status());
    }
}
