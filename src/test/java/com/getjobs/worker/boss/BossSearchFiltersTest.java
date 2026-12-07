package com.getjobs.worker.boss;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class BossSearchFiltersTest {
    @Test void allSevenSearchFiltersArePreservedInTheRequestUrl() {
        var config = new BossConfig();
        config.setJobType("1901");
        config.setSalary(List.of("405"));
        config.setExperience(List.of("108", "101"));
        config.setDegree(List.of("203"));
        config.setIndustry(List.of("100020"));
        config.setScale(List.of("302"));
        String query = java.net.URI.create(Boss.buildSearchUrl(config, "101280600")).getQuery();
        var parameters = java.util.Arrays.stream(query.split("&")).map(part -> part.split("=", 2))
                .collect(java.util.stream.Collectors.toMap(pair -> pair[0], pair -> pair[1]));
        assertEquals(java.util.Map.of("city", "101280600", "jobType", "1901", "salary", "405",
                "experience", "108,101", "degree", "203", "industry", "100020", "scale", "302"), parameters);
    }
    @Test void unlimitedOptionsDoNotAccidentallyBecomeAnActiveRestriction() {
        var config = new BossConfig();
        config.setSalary(List.of("0", "405"));
        assertEquals("https://www.zhipin.com/web/geek/jobs", Boss.buildSearchUrl(config, "0"));
    }
}
