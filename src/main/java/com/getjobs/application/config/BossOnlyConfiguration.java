package com.getjobs.application.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.HandlerInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/** 保留旧平台数据和源码，但本维护版本不提供它们的运行入口。 */
@Configuration
public class BossOnlyConfiguration implements WebMvcConfigurer {
    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
                if (!disabled(request.getRequestURI())) return true;
                response.setStatus(410);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"message\":\"本版本仅维护 BOSS，其他平台和主动网页诊断已停用\"}");
                return false;
            }
        }).addPathPatterns("/api/**");
    }

    public static boolean disabled(String path) {
        return path.matches("/api/(liepin|51job|zhilian)(/.*)?")
                || path.matches("/api/playwright/(fingerprint|diagnose|test-navigate)");
    }
}
