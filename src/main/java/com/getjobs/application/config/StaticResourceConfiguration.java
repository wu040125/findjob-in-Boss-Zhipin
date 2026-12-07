package com.getjobs.application.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;
import java.io.IOException;

/** 同时支持源码运行与独立Jar；资源路由不能依赖当前目录存在源码。 */
@Configuration
public class StaticResourceConfiguration implements WebMvcConfigurer {
    @Override public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
            .addResourceLocations("classpath:/dist/","classpath:/static/",
                "file:src/main/resources/dist/","file:src/main/resources/static/")
            .setCachePeriod(0).resourceChain(true).addResolver(new WorkbenchResolver());
    }
    static final class WorkbenchResolver extends PathResourceResolver {
        @Override protected Resource getResource(String path,Resource location) throws IOException {
            if(path.startsWith("/")||path.contains("\\")||path.contains(":")||path.indexOf('\0')>=0
                ||java.util.Arrays.asList(path.split("/")).contains(".."))return null;
            if(path.equals("api")||path.startsWith("api/"))return null;
            // Next静态导出使用boss.html；/boss和/boss/都不能被当成目录返回。
            String page=path.replaceAll("/+$","");
            if(!page.contains(".")) {
                Resource html=super.getResource(page.isEmpty()?"index.html":page+".html",location);
                if(html!=null)return html;
                Resource index=super.getResource(page+"/index.html",location);
                if(index!=null)return index;
                return null;
            }
            // 使用父类校验资源仍在允许的目录中；缺失JS/API不回退成HTML。
            return super.getResource(path,location);
        }
    }
    @Override public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/index.html");
    }
}
