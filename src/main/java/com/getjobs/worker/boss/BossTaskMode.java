package com.getjobs.worker.boss;

/** 三种任务互斥；本地投递不会进入站内搜索。 */
public enum BossTaskMode {
    SEARCH_ONLY, SEARCH_AND_APPLY, LOCAL_APPLY;
    public boolean searches() { return this != LOCAL_APPLY; }
    public boolean sends() { return this != SEARCH_ONLY; }
}
