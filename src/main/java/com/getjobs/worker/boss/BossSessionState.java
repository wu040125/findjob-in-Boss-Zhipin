package com.getjobs.worker.boss;

import java.net.URI;
import java.util.function.LongSupplier;

/** 登录证据与风控状态。只处理已有观察结果，不访问网络、不刷新页面。 */
public final class BossSessionState {
    private final LongSupplier clock;
    private String state = "STOPPED";
    private String reason = "浏览器尚未启动";
    private long observedAt;
    private long authenticatedAt;
    private long retryAfter;
    private boolean storedSession;
    private boolean serverRejected;
    private boolean taskActive;
    public synchronized void taskActive(boolean active) {taskActive=active;}

    public BossSessionState() { this(System::currentTimeMillis); }
    public BossSessionState(LongSupplier clock) { this.clock = clock; }

    public record Snapshot(String state, String reason, boolean canStart, boolean storedSession,
                           long observedAt, long authenticatedAt, long retryAfter) {}

    public synchronized void observe(String url, boolean authenticated, boolean loginVisible,
                                     boolean challenge, boolean storedSession) {
        observedAt = clock.getAsLong();
        this.storedSession = storedSession;
        if (observedAt < retryAfter) return;
        if (serverRejected) return;
        if (!isBossUrl(url)) { change("UNKNOWN", "当前页面不是 BOSS 业务页面"); return; }
        String path = URI.create(url).getPath();
        if (challenge || path.matches("(?i).*(security-check|captcha|verify-slider|/verify[/.]).*")) {
            change("VERIFICATION_REQUIRED", "需要人工完成站内验证，任务已停止");
        } else if (loginVisible || path.startsWith("/web/user")) {
            change("LOGIN_REQUIRED", "请打开登录窗口完成登录");
        } else if (authenticated) {
            authenticatedAt = observedAt;
            change("READY", "已在现有页面确认登录");
        } else {
            if(!taskActive||!"READY".equals(state))
                change("UNKNOWN", storedSession ? "已保存登录资料，当前页面尚未确认登录" : "页面未提供明确登录证据");
        }
    }

    public synchronized void httpStatus(String url, int status) {
        if (!isBossUrl(url) || !URI.create(url).getPath().startsWith("/wapi/zpgeek/")) return;
        if (status == 429) {
            retryAfter = clock.getAsLong() + 30 * 60_000L;
            change("RATE_LIMITED", "站内返回限流，至少停止操作 30 分钟");
        } else if (status == 401) {
            serverRejected = true;
            change("LOGIN_REQUIRED", "站内业务请求返回未登录，请重新连接或登录");
        } else if (status == 403) {
            serverRejected = true;
            change("VERIFICATION_REQUIRED", "站内业务请求拒绝访问，等待人工检查");
        }
    }

    /** 仅用于用户明确重新连接并将打开新业务页面的流程，不用于定时探活。 */
    public synchronized void beginManualConnection() {
        if (clock.getAsLong() < retryAfter) return;
        serverRejected = false;
        change("UNKNOWN", "正在重新连接并确认登录");
    }

    public synchronized void unavailable(String reason) { change("NETWORK_ERROR", reason); }
    public synchronized void closed() { change("STOPPED", "浏览器已关闭，已保存的登录资料保留在本机"); }
    private void change(String state, String reason) { this.state = state; this.reason = reason; }

    public synchronized Snapshot snapshot() {
        String current = state;
        String message = reason;
        if ("READY".equals(state) && !taskActive && clock.getAsLong() - observedAt > 120_000) {
            current = "UNKNOWN";
            message = "登录证据已过期，等待下次只读检查";
        }
        return new Snapshot(current, message, "READY".equals(current) && clock.getAsLong() >= retryAfter,
                storedSession, observedAt, authenticatedAt, retryAfter);
    }

    public synchronized boolean blocked() {
        return switch (state) {
            case "LOGIN_REQUIRED", "VERIFICATION_REQUIRED", "RATE_LIMITED", "NETWORK_ERROR" -> true;
            default -> false;
        };
    }

    private static boolean isBossUrl(String url) {
        try {
            URI uri = URI.create(url);
            String host = uri.getHost();
            return "https".equalsIgnoreCase(uri.getScheme()) && host != null
                    && (host.equals("zhipin.com") || host.endsWith(".zhipin.com"));
        } catch (IllegalArgumentException error) { return false; }
    }
}
