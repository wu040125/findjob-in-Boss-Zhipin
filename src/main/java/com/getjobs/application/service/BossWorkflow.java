package com.getjobs.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.getjobs.application.entity.*;
import com.getjobs.worker.boss.BossTaskMode;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import javax.sql.DataSource;
import java.security.MessageDigest;
import java.util.*;

/** 条件确认与模式保存在本机；条件变动后旧确认立即失效。 */
@Service @RequiredArgsConstructor
public class BossWorkflow {
    private final DataSource source;
    private final BossService bosses;
    @PostConstruct public void initialize() {
        try(var c=source.getConnection(); var s=c.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS boss_workflow (id INTEGER PRIMARY KEY CHECK(id=1),mode TEXT NOT NULL,confirmed_rules TEXT NOT NULL)");
            s.executeUpdate("INSERT OR IGNORE INTO boss_workflow VALUES(1,'SEARCH_ONLY','')");
        } catch(Exception e) { throw new IllegalStateException("无法读取任务设置",e); }
    }
    public record Settings(BossTaskMode mode, boolean requirementsConfirmed) {}
    public Settings settings() {
        try(var c=source.getConnection(); var s=c.createStatement(); var r=s.executeQuery("SELECT mode,confirmed_rules FROM boss_workflow WHERE id=1")) {
            if(!r.next()) throw new IllegalStateException("任务设置不存在");
            return new Settings(BossTaskMode.valueOf(r.getString(1)),r.getString(2).equals(currentFingerprint()));
        } catch(Exception e) { throw new IllegalStateException("无法读取任务设置",e); }
    }
    public void mode(BossTaskMode mode) { update("mode",Objects.requireNonNull(mode).name()); }
    public void confirm() {
        var config=bosses.getFirstConfig();
        if(config==null || config.getKeywords()==null || bosses.parseListString(config.getKeywords()).isEmpty()
                || config.getCityCode()==null || config.getCityCode().isBlank()) throw new IllegalArgumentException("请先填写关键词和城市");
        update("confirmed_rules",currentFingerprint());
    }
    private void update(String column,String value) {
        if(!Set.of("mode","confirmed_rules").contains(column)) throw new IllegalArgumentException();
        try(var c=source.getConnection(); var p=c.prepareStatement("UPDATE boss_workflow SET "+column+"=? WHERE id=1")) {
            p.setString(1,value); p.executeUpdate();
        } catch(Exception e) { throw new IllegalStateException("无法保存任务设置",e); }
    }
    private String currentFingerprint() { return fingerprint(bosses.getFirstConfig(),bosses.getAllBlacklist()); }
    public static String fingerprint(BossConfigEntity config,List<BlacklistEntity> blacklist) {
        try {
            // 只序列化会影响投递的标量字段。异步任务的类加载器不一定能发现日期模块，
            // createdAt/updatedAt也不属于条件摘要，不能先序列化整条数据库实体。
            var mapper=new ObjectMapper();
            var keys=List.of("keywords","cityCode","jobType","salary","expectedSalaryMin","expectedSalaryMax","experience","degree","industry","scale","stage","filterDeadHr","sayHi","waitTime");
            var values=Arrays.asList(config.getKeywords(),config.getCityCode(),config.getJobType(),config.getSalary(),
                    config.getExpectedSalaryMin(),config.getExpectedSalaryMax(),config.getExperience(),config.getDegree(),
                    config.getIndustry(),config.getScale(),config.getStage(),config.getFilterDeadHr(),config.getSayHi(),config.getWaitTime());
            var fields=new TreeMap<String,String>();
            for(int i=0;i<keys.size();i++) fields.put(keys.get(i),mapper.valueToTree(values.get(i)).toString());
            fields.put("exclusions",blacklist.stream().map(b->b.getType()+":"+b.getValue()).sorted().toList().toString());
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(mapper.writeValueAsBytes(fields)));
        } catch(Exception e) { throw new IllegalStateException("无法确认筛选条件",e); }
    }
}
