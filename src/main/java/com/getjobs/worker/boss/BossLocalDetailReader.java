package com.getjobs.worker.boss;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.WaitUntilState;
import org.json.JSONObject;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** 只读当前详情：支持直接返回HTML和异步JSON两种页面，不发起额外接口请求。 */
final class BossLocalDetailReader {
    private BossLocalDetailReader() {}

    static String open(Page page,String url,String expectedId,Supplier<Boolean> stop) {
        return open(page,url,expectedId,stop,8_000);
    }

    static String open(Page page,String url,String expectedId,Supplier<Boolean> stop,long timeout) {
        if(stopped(stop))return null;
        String[] responseBody={null};
        Consumer<Response> listener=response->{
            if(!response.url().contains("/wapi/zpgeek/job/detail.json") || response.status()!=200)return;
            try {
                String body=response.text();
                JSONObject data=new JSONObject(body).optJSONObject("zpData");
                JSONObject info=data==null?null:data.optJSONObject("jobInfo");
                if(info!=null&&expectedId.equals(info.optString("encryptId")))responseBody[0]=body;
            } catch(RuntimeException ignored) { /* 未完成的可选响应不能使HTML页面失败。 */ }
        };
        page.onResponse(listener);
        try {
            page.navigate(url,new Page.NavigateOptions().setTimeout(15_000).setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
            long deadline=System.nanoTime()+timeout*1_000_000;
            do {
                if(stopped(stop))return null;
                String current=page.url();
                if(current.contains("/passport/")||current.contains("/safe/")||current.contains("security-check"))
                    throw new IllegalStateException("需要检查登录或完成站内验证，已停止本轮任务");
                if(responseBody[0]!=null)return responseBody[0];
                Object body=page.evaluate(DOM_FIELDS,expectedId);
                if(body instanceof String text&&!text.isBlank())return text;
                if(System.nanoTime()>=deadline)return null;
                page.waitForTimeout(200);
            }while(true);
        } finally {page.offResponse(listener);}
    }

    private static boolean stopped(Supplier<Boolean> stop) {return stop!=null&&Boolean.TRUE.equals(stop.get());}

    // 从本岗位限定容器读取，不能误取推荐列表、公司简介或其他岗位的字段。
    static final String DOM_FIELDS="""
        expectedId => {
          const id=location.pathname.match(/^\\/job_detail\\/([A-Za-z0-9_-]+)\\.html$/)?.[1];
          if(id!==expectedId || (window._jobInfo?.job_id && window._jobInfo.job_id!==expectedId))return null;
          const text=s=>(document.querySelector(s)?.textContent||'').trim();
          const company=document.querySelector('.sider-company .company-info a[title]');
          const name=text('.info-primary h1'),salary=text('.info-primary .salary');
          const brand=company?.getAttribute('title')?.trim()||text('.sider-company .company-info');
          if(!name||!salary||!brand)return null;
          const parentText=s=>(document.querySelector(s)?.parentElement?.textContent||'').trim();
          const recruiter=text('.boss-info-attr').split(/[·•]/).slice(1).join('·').trim();
          return JSON.stringify({zpData:{
            jobInfo:{encryptId:id,jobName:name,salaryDesc:salary,
              locationName:text('.info-primary .text-city'),experienceName:text('.info-primary .text-experiece'),
              degreeName:text('.info-primary .text-degree')},
            brandComInfo:{brandName:brand,industryName:parentText('.sider-company .icon-industry'),
              scaleName:parentText('.sider-company .icon-scale'),stageName:parentText('.sider-company .icon-stage')},
            bossInfo:{title:recruiter,activeTimeDesc:text('.boss-active-time')}
          }});
        }
        """;
}
