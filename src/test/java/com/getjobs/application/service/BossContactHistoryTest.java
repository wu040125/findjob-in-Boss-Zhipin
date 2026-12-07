package com.getjobs.application.service;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class BossContactHistoryTest {
    @TempDir Path folder;
    SQLiteDataSource source;
    BossContactHistory history;
    @BeforeEach void database() throws Exception {
        source=new SQLiteDataSource();source.setUrl("jdbc:sqlite:"+folder.resolve("history.db"));
        try(var c=source.getConnection();var s=c.createStatement()) {
            s.execute("CREATE TABLE boss_data(id INTEGER PRIMARY KEY,encrypt_id TEXT,encrypt_user_id TEXT,delivery_status TEXT,updated_at TEXT)");
            s.execute("INSERT INTO boss_data VALUES(1,'sent','hr-a','已投递','2026-12-01'),(2,'unknown','hr-b','结果待确认','2026-12-01'),(3,'prior','hr-c','已沟通','2026-12-01'),(4,'filtered','hr-d','已过滤','2026-12-01')");
        }
        history=new BossContactHistory(source);history.initialize();
    }
    @Test void deletingInventoryCannotEraseConfirmedUnknownOrRecruiterHistory() throws Exception {
        try(var c=source.getConnection();var s=c.createStatement()){s.executeUpdate("DELETE FROM boss_data");}
        var restarted=new BossContactHistory(source);restarted.initialize();
        assertEquals("已投递",restarted.decision("sent","hr-a").status());
        assertEquals("已跳过",restarted.decision("new-job","hr-a").status());
        assertEquals("需核实",restarted.decision("unknown","hr-b").status());
        assertEquals("已跳过",restarted.decision("prior","hr-c").status());
        assertNull(restarted.decision("filtered","hr-d"),"过滤不代表发生联系");
    }
    @Test void weakObservationsNeverDowngradeConfirmedEvidenceAndMigrationIsIdempotent() {
        history.remember("sent","hr-a","UNKNOWN","test");history.initialize();
        assertEquals("已投递",history.decision("sent","hr-a").status());
        assertEquals(3,history.count());
    }
    @Test void freshOutcomesPersistWithoutInventoryAndDoNotUseRawSqlInput() {
        history.remember("fresh","hr-new","CONFIRMED","站内确认");
        assertEquals("已投递",history.decision("fresh","hr-new").status());
        assertEquals("已跳过",history.decision("another","hr-new").status());
        assertNull(history.decision("x' OR 1=1 --",null));
    }
    @Test void migrationKeepsOriginalRecordTime() throws Exception {
        try(var c=source.getConnection();var p=c.prepareStatement("SELECT first_at FROM boss_contact_history WHERE job_id='sent'");var r=p.executeQuery()) {
            assertTrue(r.next());assertEquals("2026-11-30T16:00:00Z",r.getString(1));
        }
    }
}
