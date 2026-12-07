package com.getjobs;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * GetJobs应用程序启动类
 * 自动化求职平台的主入口
 *
 * @author GetJobs
 * @version 0.0.1-SNAPSHOT
 */
@SpringBootApplication(scanBasePackages = "com.getjobs")
@EnableScheduling
@EnableAsync
public class GetJobsApplication {
    public static void main(String[] args) {
        try {com.getjobs.application.init.CleanDatabaseBootstrap.ensure(java.nio.file.Path.of("db","getjobs.db"));}
        catch(Exception e){throw new IllegalStateException("初始化本地空数据库失败；原有文件不会覆盖",e);}
        SpringApplication.run(GetJobsApplication.class, args);
    }
}
