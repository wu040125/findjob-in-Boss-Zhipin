package com.getjobs.application.service;

import javax.sql.DataSource;
import java.sql.*;
import java.time.Instant;

/** 单账号的持久联系证据；岗位明细清理不会删除本表。 */
public final class BossContactHistory {
    private static final String ACCOUNT = "primary-boss-account";
    private final DataSource source;
    public BossContactHistory(DataSource source) { this.source = source; }
    public record Decision(String status, String reason) {}

    /** 幂等迁移旧状态和额度台账，较弱证据不能覆盖已确认结果。 */
    public synchronized void initialize() {
        try (var c = source.getConnection(); var s = c.createStatement()) {
            s.execute("PRAGMA busy_timeout=5000");
            c.setAutoCommit(false);
            s.executeUpdate("CREATE TABLE IF NOT EXISTS boss_contact_history (account TEXT NOT NULL,job_id TEXT NOT NULL,hr_id TEXT,outcome TEXT NOT NULL,source TEXT NOT NULL,first_at TEXT NOT NULL,last_at TEXT NOT NULL,PRIMARY KEY(account,job_id))");
            s.executeUpdate("CREATE INDEX IF NOT EXISTS boss_contact_hr ON boss_contact_history(account,hr_id)");
            if (table(c, "boss_data")) {
                try (var r = s.executeQuery("SELECT encrypt_id,encrypt_user_id,delivery_status,updated_at FROM boss_data WHERE delivery_status IN ('已投递','已沟通','结果待确认','需核实','投递中','投递失败')")) {
                    while (r.next()) remember(c, r.getString(1), r.getString(2), outcome(r.getString(3)), "旧岗位记录",r.getString(4));
                }
            }
            if (table(c, "boss_delivery_ledger")) {
                try (var r = s.executeQuery("SELECT job_id,status,created_at FROM boss_delivery_ledger WHERE account='primary-boss-account'")) {
                    while (r.next()) remember(c, r.getString(1), null, "CONFIRMED".equals(r.getString(2)) ? "CONFIRMED" : "UNKNOWN", "额度台账",r.getString(3));
                }
            }
            c.commit();
        } catch (SQLException e) { throw failure(e); }
    }
    private boolean table(Connection c, String name) throws SQLException {
        try (var p = c.prepareStatement("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?")) {
            p.setString(1, name); try (var r = p.executeQuery()) { return r.next(); }
        }
    }
    static String outcome(String status) {
        return switch (status) { case "已投递" -> "CONFIRMED"; case "已沟通" -> "EXISTING"; default -> "UNKNOWN"; };
    }
    public void remember(String jobId, String hrId, String outcome, String evidence) {
        if (!java.util.Set.of("CONFIRMED", "EXISTING", "UNKNOWN").contains(outcome)) throw new IllegalArgumentException("未知联系结果");
        try (var c = source.getConnection()) { remember(c, jobId, hrId, outcome, evidence,null); }
        catch (SQLException e) { throw failure(e); }
    }
    private void remember(Connection c, String jobId, String hrId, String outcome, String evidence,String recordedAt) throws SQLException {
        if (jobId == null || jobId.isBlank()) {
            if (hrId == null || hrId.isBlank()) return;
            jobId = "hr:" + hrId;
        }
        String sql = "INSERT INTO boss_contact_history VALUES(?,?,?,?,?,?,?) ON CONFLICT(account,job_id) DO UPDATE SET "
            + "hr_id=COALESCE(NULLIF(excluded.hr_id,''),boss_contact_history.hr_id),"
            + "outcome=CASE WHEN boss_contact_history.outcome='CONFIRMED' THEN 'CONFIRMED' WHEN excluded.outcome='CONFIRMED' THEN 'CONFIRMED' WHEN boss_contact_history.outcome='EXISTING' THEN 'EXISTING' ELSE excluded.outcome END,"
            + "source=CASE WHEN boss_contact_history.outcome='CONFIRMED' AND excluded.outcome<>'CONFIRMED' THEN boss_contact_history.source ELSE excluded.source END,first_at=MIN(boss_contact_history.first_at,excluded.first_at),last_at=MAX(boss_contact_history.last_at,excluded.last_at)";
        try (var p = c.prepareStatement(sql)) {
            String now = timestamp(recordedAt);
            p.setString(1, ACCOUNT); p.setString(2, jobId); p.setString(3, hrId); p.setString(4, outcome);
            p.setString(5, evidence); p.setString(6, now); p.setString(7, now); p.executeUpdate();
        }
    }
    private String timestamp(String value) {
        if(value!=null&&!value.isBlank()) {
            try{return Instant.parse(value).toString();}catch(java.time.format.DateTimeParseException ignored){}
            try{return java.time.LocalDateTime.parse(value.replace(' ','T')).atZone(java.time.ZoneId.of("Asia/Shanghai")).toInstant().toString();}catch(java.time.format.DateTimeParseException ignored){}
            try{return java.time.LocalDate.parse(value).atStartOfDay(java.time.ZoneId.of("Asia/Shanghai")).toInstant().toString();}catch(java.time.format.DateTimeParseException ignored){}
        }
        return Instant.now().toString();
    }
    /** 精确岗位优先，其次招聘人。未知结果也禁止自动重发。 */
    public Decision decision(String jobId, String hrId) {
        String sql = "SELECT job_id,outcome FROM boss_contact_history WHERE account=? AND (job_id=? OR (NULLIF(?,'') IS NOT NULL AND hr_id=?)) ORDER BY (job_id=?) DESC,CASE outcome WHEN 'CONFIRMED' THEN 0 WHEN 'EXISTING' THEN 1 ELSE 2 END LIMIT 1";
        try (var c = source.getConnection(); var p = c.prepareStatement(sql)) {
            p.setString(1, ACCOUNT); p.setString(2, jobId); p.setString(3, hrId); p.setString(4, hrId); p.setString(5, jobId);
            try (var r = p.executeQuery()) {
                if (!r.next()) return null;
                if ("UNKNOWN".equals(r.getString(2))) return new Decision("需核实", "该岗位或招聘人曾尝试联系，结果不明确，禁止自动重发");
                if (java.util.Objects.equals(jobId, r.getString(1)) && "CONFIRMED".equals(r.getString(2))) return new Decision("已投递", "已有确认发送记录");
                return new Decision("已跳过", "该岗位或招聘人已有联系记录");
            }
        } catch (SQLException e) { throw failure(e); }
    }
    public long count() {
        try (var c = source.getConnection(); var s = c.createStatement(); var r = s.executeQuery("SELECT COUNT(*) FROM boss_contact_history")) { return r.next() ? r.getLong(1) : 0; }
        catch (SQLException e) { throw failure(e); }
    }
    private IllegalStateException failure(SQLException e) { return new IllegalStateException("联系历史读写失败，已阻止发送或清理", e); }
}
