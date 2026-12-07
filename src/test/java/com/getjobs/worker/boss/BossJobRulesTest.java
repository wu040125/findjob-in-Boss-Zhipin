package com.getjobs.worker.boss;

import com.getjobs.application.entity.BossJobDataEntity;
import com.getjobs.application.service.BossService;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Set;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class BossJobRulesTest {
    @Test void exclusionsAreFieldSpecificAndTravelOrTechnicalSalesAreNotAutomaticallyRejected() {
        var data=mock(BossService.class);
        when(data.getBlackCompanies()).thenReturn(Set.of("外包","派遣"));
        when(data.getBlackJobs()).thenReturn(Set.of("JAVA"));
        var boss=new Boss(data,null,null);var config=new BossConfig();
        config.setCityCode(List.of());config.setExpectedSalary(List.of(7,0));boss.setConfig(config);boss.prepare();
        var job=new BossJobDataEntity();job.setSalary("8-12K");job.setJobName("FAE技术销售，接受出差");job.setCompanyName("硬件科技");
        job.setJobDescription("可提供客户现场支持，不接受外包");
        assertNull(boss.jobRejection(job));
        job.setCompanyName("某劳务派遣公司");assertEquals("公司关键词命中：派遣",boss.jobRejection(job));
        job.setCompanyName("硬件科技");job.setJobName("java工程师");assertEquals("岗位关键词命中：JAVA",boss.jobRejection(job));
        job.setJobName("嵌入式");job.setSalary("面议");assertTrue(boss.jobRejection(job).startsWith("薪资"));
        job.setSalary("5-20K");assertTrue(boss.jobRejection(job).startsWith("薪资"),"最高薪资不能代替底薪");
    }
}
