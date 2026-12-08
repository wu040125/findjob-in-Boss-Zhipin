package com.getjobs.worker.boss;

import com.getjobs.application.entity.BossOptionEntity;
import com.getjobs.application.service.BossService;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BossLocalRequirementsTest {
    @Test void localModeWithConfiguredCityNeverNavigatesToSearch() {
        var boss=new Boss(mock(BossService.class),null,null);
        var config=new BossConfig();config.setTaskMode(BossTaskMode.LOCAL_APPLY);config.setCityCode(List.of("101280600"));
        boss.setConfig(config);var page=mock(com.microsoft.playwright.Page.class);boss.setPage(page);
        assertEquals(0,boss.execute());verifyNoInteractions(page);
    }
    @Test void freshLocalDetailsMustMatchTypeAndExperienceAndCannotBorrowAnotherJobsResponse() {
        var service=mock(BossService.class);
        for(var pair:List.of(new String[]{"jobType","1901","全职"},new String[]{"experience","108","应届毕业生"})) {
            var option=new BossOptionEntity();option.setName(pair[2]);when(service.getOptionByTypeAndCode(pair[0],pair[1])).thenReturn(option);
        }
        var config=new BossConfig();config.setJobType("1901");config.setExperience(List.of("108"));config.setExpectedSalary(List.of(7,0));
        var boss=new Boss(service,null,null);boss.setConfig(config);
        String fixture="{\"zpData\":{\"jobInfo\":{\"encryptId\":\"job\",\"salaryDesc\":\"8-12K\",\"jobTypeName\":\"全职\",\"experienceName\":\"应届毕业生\"}}}";
        assertTrue(boss.matchesLocalDetailJson(fixture,"job"));
        assertFalse(boss.matchesLocalDetailJson(fixture,"other-job"));
        assertFalse(boss.matchesLocalDetailJson(fixture.replace("应届毕业生","3-5年"),"job"));
        assertFalse(boss.matchesLocalDetailJson(fixture.replace("全职","兼职"),"job"));
        assertFalse(boss.matchesLocalDetailJson("{}","job"));
        String noType=fixture.replace("\"jobTypeName\":\"全职\",", "");
        assertFalse(boss.matchesLocalDetailJson(noType,"job"));
        assertTrue(boss.matchesLocalDetailJson(noType,"job",true),"仅缺失类型可由相同搜索条件的依据补足");
        assertFalse(boss.matchesLocalDetailJson(fixture.replace("全职","兼职"),"job",true));
        assertFalse(boss.matchesLocalDetailJson(noType.replace("应届毕业生","3-5年"),"job",true));
    }
}
