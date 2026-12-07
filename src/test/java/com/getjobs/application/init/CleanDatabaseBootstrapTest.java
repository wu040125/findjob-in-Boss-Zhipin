package com.getjobs.application.init;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.sql.DriverManager;
import static org.junit.jupiter.api.Assertions.*;

class CleanDatabaseBootstrapTest {
    @TempDir Path root;
    @Test void cleanInstallHasPublicOptionsButNoUserDataAndExistingFileIsUntouched() throws Exception {
        Path file=root.resolve("db/jobs.db");CleanDatabaseBootstrap.ensure(file);
        try(var c=DriverManager.getConnection("jdbc:sqlite:"+file);var s=c.createStatement()) {
            for(String table:java.util.List.of("boss_data","cookie","boss_config","boss_blacklist","boss_delivery_ledger","boss_contact_history")) {
                try(var r=s.executeQuery("SELECT COUNT(*) FROM "+table)){assertTrue(r.next());assertEquals(0,r.getInt(1),table);}
            }
            try(var r=s.executeQuery("SELECT COUNT(*) FROM boss_option")){r.next();assertTrue(r.getInt(1)>500);}
            s.execute("INSERT INTO cookie(platform,cookie_value) VALUES('boss','fixture-only')");
        }
        CleanDatabaseBootstrap.ensure(file);
        try(var c=DriverManager.getConnection("jdbc:sqlite:"+file);var s=c.createStatement();var r=s.executeQuery("SELECT cookie_value FROM cookie")){r.next();assertEquals("fixture-only",r.getString(1));}
    }
}
