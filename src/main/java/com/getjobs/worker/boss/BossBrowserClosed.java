package com.getjobs.worker.boss;

/** 浏览器生命周期中断不能当作单个岗位/关键词失败重试。 */
public final class BossBrowserClosed extends RuntimeException {
    public static final String MESSAGE="浏览器页面或窗口已关闭，本轮任务已停止；已保存记录保留。请检查登录后重新开始。";
    public BossBrowserClosed(Throwable cause){super(MESSAGE,cause);}
    public static boolean causedBy(Throwable error) {
        for(int i=0;error!=null&&i<16;i++,error=error.getCause()) {
            if(error instanceof BossBrowserClosed)return true;
            String message=error.getMessage();
            if(message!=null&&(message.contains("TargetClosedError")||message.contains("Target page, context or browser has been closed")||message.contains("Browser has been closed")))return true;
        }
        return false;
    }
}
