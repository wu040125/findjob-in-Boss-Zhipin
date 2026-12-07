package com.getjobs.worker.boss;

import com.google.gson.JsonObject;
import com.microsoft.playwright.Page;

/** Chrome默认的新建标签会激活窗口，投递详情明确以background target创建。 */
public final class BossBrowserPages {
    private BossBrowserPages() {}
    public static Page createBackground(Page source) {
        var control=source.context().newCDPSession(source);
        try {
            var params=new JsonObject();params.addProperty("url","about:blank");params.addProperty("background",true);
            return source.context().waitForPage(()->control.send("Target.createTarget",params));
        } finally { control.detach(); }
    }
    public static void minimize(Page page) {
        var control=page.context().newCDPSession(page);
        try {
            var window=control.send("Browser.getWindowForTarget");
            var params=new JsonObject();params.add("windowId",window.get("windowId"));
            var bounds=new JsonObject();bounds.addProperty("windowState","minimized");params.add("bounds",bounds);
            control.send("Browser.setWindowBounds",params);
        } finally { control.detach(); }
    }
}
