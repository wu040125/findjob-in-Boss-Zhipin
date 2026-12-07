package com.getjobs.application.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.FileSystemResource;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class StaticResourceConfigurationTest {
    @TempDir Path folder;
    @Test void flatExportResolvesBothPageFormsWithoutServingDirectories() throws Exception {
        Files.createDirectory(folder.resolve("boss"));Files.writeString(folder.resolve("boss.html"),"BOSS page");
        var resolver=new StaticResourceConfiguration.WorkbenchResolver();var location=new FileSystemResource(folder.toString()+"/");
        for(String path:java.util.List.of("boss","boss/","boss.html"))
            assertEquals("BOSS page",resolver.getResource(path,location).getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }
    @Test void missingAssetsAndApisDoNotFallBackToHtmlOrEscapeResourceRoot() throws Exception {
        Path assets=Files.createDirectory(folder.resolve("public"));Files.writeString(assets.resolve("index.html"),"index");
        Files.writeString(folder.resolve("outside.html"),"private fixture");
        var resolver=new StaticResourceConfiguration.WorkbenchResolver();var location=new FileSystemResource(assets.toString()+"/");
        for(String path:java.util.List.of("api/missing","_next/missing.js","unmatched","../outside.html"))assertNull(resolver.getResource(path,location),path);
    }
}
