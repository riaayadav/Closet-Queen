package com.closetmuse;

import com.closetmuse.controller.ApiServlet;
import com.closetmuse.dao.Database;
import org.apache.catalina.startup.Tomcat;
import jakarta.servlet.MultipartConfigElement;
import java.nio.file.*;

public final class Main {
    public static void main(String[] args) throws Exception {
        Database.initialize();
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        Tomcat server = new Tomcat();
        server.setBaseDir("target/tomcat");
        server.setPort(port);
        server.getConnector().setProperty("address", System.getenv().getOrDefault("BIND_ADDRESS", "127.0.0.1"));
        var context = server.addContext("", Path.of("src/main/webapp").toAbsolutePath().toString());
        context.setUseHttpOnly(true);
        context.setSessionTimeout(30);
        var api = Tomcat.addServlet(context, "api", new ApiServlet());
        api.setMultipartConfigElement(new MultipartConfigElement(System.getProperty("java.io.tmpdir"), 5*1024*1024, 6*1024*1024, 0));
        context.addServletMappingDecoded("/api/*", "api");
        Tomcat.addServlet(context, "static", new org.apache.catalina.servlets.DefaultServlet());
        context.addServletMappingDecoded("/", "static");
        context.addWelcomeFile("index.html");
        server.start();
        System.out.println("\nCloset Muse is ready: http://localhost:" + port + "\n");
        server.getServer().await();
    }
}
