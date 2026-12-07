package com.getjobs.application.service;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import javax.sql.DataSource;
import java.sql.*;
import java.time.*;
import java.util.UUID;

/** 本机单账号台账；更换Cookie、重启、跨日都不能重发未知岗位。 */
@Service
public class BossDailyQuota {
    public static final int DAILY_LIMIT = 120;
    private static final String ACCOUNT = "primary-boss-account";
    private final DataSource source;
    private final Clock clock;
    @org.springframework.beans.factory.annotation.Value("${boss.daily-limit:0}")
    private int startupLimit;
    @Autowired public BossDailyQuota(DataSource source) { this(source, Clock.systemUTC()); }
    public BossDailyQuota(DataSource source, Clock clock) { this.source=source; this.clock=clock; }
    private String day() { return LocalDate.now(clock.withZone(ZoneId.of("Asia/Shanghai"))).toString(); }
    public record Snapshot(String day, int limit, int used, int confirmed, int uncertain, int external, int remaining) {}

    @PostConstruct public void initialize() {
        try (var c=source.getConnection(); var s=c.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS boss_delivery_ledger (id TEXT PRIMARY KEY, account TEXT NOT NULL, day TEXT NOT NULL, job_id TEXT NOT NULL, status TEXT NOT NULL, created_at TEXT NOT NULL, UNIQUE(account,job_id))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS boss_external_usage (account TEXT NOT NULL,day TEXT NOT NULL,used INTEGER NOT NULL,PRIMARY KEY(account,day))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS boss_limits (id INTEGER PRIMARY KEY CHECK(id=1),daily_limit INTEGER NOT NULL CHECK(daily_limit BETWEEN 1 AND 10000))");
            s.executeUpdate("INSERT OR IGNORE INTO boss_limits VALUES(1,120)");
        } catch (SQLException e) { throw failure(e); }
        if(startupLimit!=0)setDailyLimit(startupLimit);
    }
    public int dailyLimit() {
        try(var c=source.getConnection();var s=c.createStatement();var r=s.executeQuery("SELECT daily_limit FROM boss_limits WHERE id=1")){if(!r.next())throw new IllegalStateException("每日上限不存在");return r.getInt(1);}
        catch(SQLException e){throw failure(e);}
    }
    /** 修改本地自动化上限，绝不改写已使用次数或联系台账。 */
    public void setDailyLimit(int limit) {
        if(limit<1||limit>10000)throw new IllegalArgumentException("每日上限需为1到10000的整数");
        try(var c=source.getConnection();var p=c.prepareStatement("UPDATE boss_limits SET daily_limit=? WHERE id=1")){p.setInt(1,limit);p.executeUpdate();}
        catch(SQLException e){throw failure(e);}
    }
    /** 在第一个沟通点击之前原子占用额度。null表示已用尽或岗位已有尝试。 */
    public String reserve(String jobId) {
        String id=UUID.randomUUID().toString();
        String sql="INSERT OR IGNORE INTO boss_delivery_ledger(id,account,day,job_id,status,created_at) "
                + "SELECT ?,?,?,?,'RESERVED',? WHERE (SELECT COUNT(*) FROM boss_delivery_ledger WHERE account=? AND day=?) "
                + "+ COALESCE((SELECT used FROM boss_external_usage WHERE account=? AND day=?),0) < (SELECT daily_limit FROM boss_limits WHERE id=1)";
        try (var c=source.getConnection(); var p=c.prepareStatement(sql)) {
            try(var s=c.createStatement()) { s.execute("PRAGMA busy_timeout=5000"); }
            String today=day();
            p.setString(1,id); p.setString(2,ACCOUNT); p.setString(3,today); p.setString(4,jobId);
            p.setString(5,clock.instant().toString()); p.setString(6,ACCOUNT); p.setString(7,today);
            p.setString(8,ACCOUNT); p.setString(9,today);
            return p.executeUpdate()==1 ? id : null;
        } catch (SQLException e) { throw failure(e); }
    }
    public void complete(String id, boolean confirmed) {
        try(var c=source.getConnection(); var p=c.prepareStatement("UPDATE boss_delivery_ledger SET status=? WHERE id=? AND account=?")) {
            p.setString(1,confirmed?"CONFIRMED":"UNKNOWN"); p.setString(2,id); p.setString(3,ACCOUNT); p.executeUpdate();
        } catch(SQLException e) { throw failure(e); }
    }
    /** 仅在明确尚未点击时撤回预占；已完成尝试不能用此接口减少额度。 */
    public void releaseUnstarted(String id) {
        try(var c=source.getConnection();var p=c.prepareStatement("DELETE FROM boss_delivery_ledger WHERE id=? AND account=? AND status='RESERVED'")) {
            p.setString(1,id);p.setString(2,ACCOUNT);p.executeUpdate();
        } catch(SQLException e){throw failure(e);}
    }
    public Snapshot snapshot() {
        String today=day();
        try(var c=source.getConnection(); var p=c.prepareStatement("SELECT COUNT(*),COALESCE(SUM(status='CONFIRMED'),0),(SELECT daily_limit FROM boss_limits WHERE id=1) FROM boss_delivery_ledger WHERE account=? AND day=?")) {
            p.setString(1,ACCOUNT); p.setString(2,today);
            try(var r=p.executeQuery()) {
                if(!r.next()) throw new IllegalStateException("无法读取每日用量");
                int count=r.getInt(1), confirmed=r.getInt(2), external=external(c,today);
                int used=count+external;
                int limit=r.getInt(3);
                return new Snapshot(today,limit,used,confirmed,count-confirmed,external,Math.max(0,limit-used));
            }
        } catch(SQLException e) { throw failure(e); }
    }
    private int external(Connection c,String today) throws SQLException {
        try(var p=c.prepareStatement("SELECT used FROM boss_external_usage WHERE account=? AND day=?")) {
            p.setString(1,ACCOUNT); p.setString(2,today);
            try(var r=p.executeQuery()) { return r.next()?r.getInt(1):0; }
        }
    }
    /** 补记同账号在App等处的当日用量，只能增加，避免重置绕过上限。 */
    public void recordExternalUsed(int used) {
        if(used<0 || used>10000) throw new IllegalArgumentException("数量需为0到10000");
        try(var c=source.getConnection(); var p=c.prepareStatement("INSERT INTO boss_external_usage(account,day,used) VALUES(?,?,?) ON CONFLICT(account,day) DO UPDATE SET used=excluded.used WHERE excluded.used>=boss_external_usage.used")) {
            p.setString(1,ACCOUNT); p.setString(2,day()); p.setInt(3,used);
            if(p.executeUpdate()!=1) throw new IllegalArgumentException("已记入的当日用量不能减少");
        } catch(SQLException e) { throw failure(e); }
    }
    private IllegalStateException failure(SQLException e) { return new IllegalStateException("无法保存或读取每日额度，已阻止投递",e); }
}
