package com.getjobs.application.init;

import java.nio.file.*;
import java.sql.*;
import java.nio.charset.StandardCharsets;
import com.fasterxml.jackson.databind.ObjectMapper;

/** 首次启动仅从公开结构及筛选字典创建新库，绝不覆盖已有库。 */
public final class CleanDatabaseBootstrap {
    private CleanDatabaseBootstrap() {}
    public static void ensure(Path target) throws Exception {
        if(Files.exists(target))return;
        Path absolute=target.toAbsolutePath();Files.createDirectories(absolute.getParent());
        Path staging=Files.createTempFile(absolute.getParent(),"initial-",".db");
        try {
            Class.forName("org.sqlite.JDBC");
            try(var c=DriverManager.getConnection("jdbc:sqlite:"+staging);var s=c.createStatement()) {
                c.setAutoCommit(false);
                try(var input=CleanDatabaseBootstrap.class.getResourceAsStream("/defaults/schema.sql")) {
                    if(input==null)throw new IllegalStateException("缺少公开数据库结构");
                    for(String sql:new String(input.readAllBytes(),StandardCharsets.UTF_8).split(";"))if(!sql.isBlank())s.execute(sql);
                }
                try(var input=CleanDatabaseBootstrap.class.getResourceAsStream("/defaults/boss-options.json");
                    var p=c.prepareStatement("INSERT INTO boss_option(type,name,code,sort_order) VALUES(?,?,?,?)")) {
                    for(var option:new ObjectMapper().readTree(input)) {
                        p.setString(1,option.path("type").asText());p.setString(2,option.path("name").asText());
                        p.setString(3,option.path("code").asText());p.setInt(4,option.path("sortOrder").asInt());p.addBatch();
                    }
                    p.executeBatch();
                }
                c.commit();
            }
            // 不带REPLACE/ATOMIC选项，确保并发首次启动也不能覆盖已出现的目标。
            try{Files.move(staging,absolute);}catch(FileAlreadyExistsException anotherStartup){/* 保留另一实例创建的库 */}
        } finally {Files.deleteIfExists(staging);}
    }
}
