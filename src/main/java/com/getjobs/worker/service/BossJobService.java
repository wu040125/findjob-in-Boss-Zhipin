package com.getjobs.worker.service;

import com.getjobs.application.service.ConfigService;
import com.getjobs.worker.boss.Boss;
import com.getjobs.worker.boss.BossConfig;
import com.getjobs.worker.dto.JobProgressMessage;
import com.getjobs.worker.manager.PlaywrightManager;
import com.microsoft.playwright.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Boss直聘任务服务
 * 管理Boss平台的投递任务执行和状态
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BossJobService implements JobPlatformService {
    private static final String PLATFORM = "boss";

    private final PlaywrightManager playwrightManager;
    private final ConfigService configService;
    private final ObjectProvider<Boss> bossProvider;

    // 任务运行状态
    private volatile boolean isRunning = false;
    // 停止标志
    private volatile boolean shouldStop = false;
    // 本次任务的开始时间（毫秒），用于判断任务是不是卡死了
    private volatile long runningSince = 0L;
    private volatile String lastMessage = "等待开始";
    private volatile boolean applicationClosing;
    private volatile String currentJob="";
    private volatile Integer current,total;
    @org.springframework.beans.factory.annotation.Autowired
    private com.getjobs.application.service.BossWorkflow workflow;

    /** HTTP返回前认领运行状态，避免启动与停止之间的异步空隙。 */
    public synchronized boolean startDelivery(Consumer<JobProgressMessage> consumer) {
        if (isRunning || applicationClosing) return false;
        claimRun();
        java.util.concurrent.CompletableFuture.runAsync(() -> executeClaimed(consumer));
        return true;
    }

    private void claimRun() {
        isRunning = true; shouldStop = false; runningSince = System.currentTimeMillis(); lastMessage = "正在检查账号和条件";
        currentJob="";current=null;total=null;
    }
    public synchronized void beginShutdown() { applicationClosing=true; stopDelivery(); }
    public boolean isApplicationClosing() { return applicationClosing; }

    @Override
    public void executeDelivery(Consumer<JobProgressMessage> progressCallback) {
        synchronized (this) {
            if (isRunning) {
                progressCallback.accept(JobProgressMessage.warning(PLATFORM, "任务已在运行中"));
                return;
            }
            claimRun();
        }
        executeClaimed(progressCallback);
    }

    private void executeClaimed(Consumer<JobProgressMessage> consumer) {
        Consumer<JobProgressMessage> progressCallback = event -> { lastMessage = event.getMessage(); consumer.accept(event); };
        try {
            // 浏览器可能已经被关掉（手动关窗口 / Chrome 崩溃），这时各字段仍非空，
            // 但每个操作都会抛 TargetClosedError。先确保浏览器可用，必要时重新拉起。
            progressCallback.accept(JobProgressMessage.info(PLATFORM, "检查浏览器状态..."));
            playwrightManager.ensureReady();
            if (shouldStop) return;
            playwrightManager.refreshBossSession();

            // 获取Boss页面实例
            Page page = playwrightManager.getBossPage();
            if (page == null) {
                progressCallback.accept(JobProgressMessage.error(PLATFORM, "Boss页面未初始化"));
                return;
            }

            // 检查是否已登录
            if (!playwrightManager.isBossTaskReady()) {
                progressCallback.accept(JobProgressMessage.error(PLATFORM, "请先登录Boss直聘"));
                return;
            }

            // 暂停后台登录监控，避免与投递流程并发访问同一Page
            playwrightManager.pauseBossMonitoring();
            playwrightManager.minimizeBossForTask();

            // 加载配置（统一从 boss_config 专表读取）
            BossConfig config = configService.getBossConfig();
            if (workflow != null) {
                var settings = workflow.settings();
                if (!settings.requirementsConfirmed()) throw new IllegalStateException("请先保存并确认投递与排除条件");
                config.setTaskMode(settings.mode());
                config.setDebugger(!settings.mode().sends());
            }
            config.setAllowRepeatChat(false);
            config.setEnableAI(false);
            config.setSendImgResume(false);
            progressCallback.accept(JobProgressMessage.info(PLATFORM, "配置加载成功"));

            progressCallback.accept(JobProgressMessage.info(PLATFORM, "开始投递任务..."));

            // 创建Boss实例并执行投递
            Boss.ProgressCallback bossCallback = (message, current, total) -> {
                this.current=current;this.total=total;
                if (current != null && total != null) {
                    progressCallback.accept(JobProgressMessage.progress(PLATFORM, message, current, total));
                } else {
                    progressCallback.accept(JobProgressMessage.info(PLATFORM, message));
                }
            };

            Boss boss = bossProvider.getObject();
            boss.setPage(page);
            boss.setConfig(config);
            boss.setProgressCallback(bossCallback);
            boss.setShouldStopCallback(this::shouldStop);
            boss.setCurrentJobCallback(value -> currentJob=value);
            boss.prepare();

            // 整个投递流程必须跑在 Playwright 专用线程上。
            // 原来跑在 ForkJoinPool 上，会和 scheduling-1 的登录监控同时操作同一条
            // Playwright 连接，导航被打断报 net::ERR_ABORTED，整个任务直接挂掉。
            int deliveredCount = playwrightManager.callOnPlaywright(boss::execute);
            if(!playwrightManager.isInitialized())progressCallback.accept(JobProgressMessage.warning(PLATFORM,com.getjobs.worker.boss.BossBrowserClosed.MESSAGE));
            else progressCallback.accept(JobProgressMessage.success(PLATFORM,
                String.format(shouldStop?"任务已停止，确认投递%d个岗位":"本轮已结束，确认投递%d个岗位", deliveredCount)));
        } catch (Exception e) {
            if(com.getjobs.worker.boss.BossBrowserClosed.causedBy(e)) {
                log.info("浏览器生命周期已结束，本轮任务退出");
                progressCallback.accept(JobProgressMessage.warning(PLATFORM,com.getjobs.worker.boss.BossBrowserClosed.MESSAGE));
            } else {
                log.error("Boss任务执行失败", e);
                progressCallback.accept(JobProgressMessage.error(PLATFORM, "任务异常，请查看本机日志；未自动重试"));
            }
        } finally {
            playwrightManager.finishBossTaskWindow();
            synchronized (this) {
                isRunning = false;
                shouldStop = false;
                runningSince = 0L;
                currentJob="";
            }
            // 恢复后台登录监控
            try {
                playwrightManager.resumeBossMonitoring();
            } catch (Exception ignored) {}
        }
    }

    @Override
    public synchronized void stopDelivery() {
        if (!isRunning) {
            return;
        }
        log.info("收到停止Boss投递任务的请求");
        shouldStop = true;

        // 由执行线程的 finally 确认退出，不能仅因超时就假装任务已经停止。
    }

    /** 任务已经跑了多久（毫秒）；没在跑返回 0 */
    public long runningForMillis() {
        long since = runningSince;
        return since == 0L ? 0L : System.currentTimeMillis() - since;
    }

    @Override
    public synchronized Map<String, Object> getStatus() {
        Map<String, Object> status = new HashMap<>();
        status.put("platform", PLATFORM);
        status.put("isRunning", isRunning);
        status.put("stopRequested", shouldStop);
        status.put("isLoggedIn", playwrightManager.isBossTaskReady());
        status.put("lastMessage", lastMessage);
        status.put("currentJob",currentJob);status.put("current",current);status.put("total",total);
        status.put("runningForMillis", runningForMillis());
        return status;
    }

    @Override
    public String getPlatformName() {
        return PLATFORM;
    }

    @Override
    public boolean isRunning() {
        return isRunning;
    }

    /**
     * 检查是否应该停止
     * 供Boss.java调用
     */
    public boolean shouldStop() {
        playwrightManager.bossTaskCheckpoint();
        return shouldStop || playwrightManager.isBossSessionBlocked();
    }


}
