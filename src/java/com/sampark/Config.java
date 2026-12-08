package com.sampark;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ResourceBundle;
import org.apache.log4j.Logger;

public class Config {

    private static String ip = "";
    private static String port = "";
    private static String name = "";
    private static String user = "";
    private static String pass = "";

    public static String download_path = "";
    public static String Upload_path = "";

    public static String getUploadPath() {
        return Upload_path;
    }

    private static final Logger logger = Logger.getLogger("file");
    private static HikariConfig hc = new HikariConfig();
    private static HikariDataSource ds;

    public static synchronized void log(String msg) {
        logger.info(msg);
    }

    public static synchronized Connection getConnection() {
        try {
            return ds.getConnection();
        } catch (SQLException e) {
            logger.info("Connection Error: " + e.getMessage());
            return null;
        }
    }

    public static synchronized void closeConnection() {
        logger.info("Destroy DB Connection...");
        if (ds != null) {
            ds.close();
        }
    }

    public static synchronized String getStackTrace(Exception e) {
        StringWriter sw = new StringWriter();
        e.printStackTrace(new PrintWriter(sw));
        return sw.toString();
    }

    static {
        try {
            System.out.println("Config Called..");
            ResourceBundle rbConfig = ResourceBundle.getBundle("db");

            ip = rbConfig.getString("dbip").trim();
            port = rbConfig.getString("dbport").trim();
            user = rbConfig.getString("dbuser").trim();
            pass = rbConfig.getString("dbpass").trim();
            name = rbConfig.getString("dbname").trim();

            // NOTE: was previously missing entirely, so Upload_path always stayed "".
            Upload_path = rbConfig.getString("upload.path").trim();

            Class.forName("com.mysql.jdbc.Driver").newInstance();

            String jdbcUrl = "jdbc:mysql://" + ip + ":" + port + "/" + name
                    + "?useSSL=false"
                    + "&useUnicode=true"
                    + "&characterEncoding=UTF-8"
                    + "&characterSetResults=UTF-8"
                    + "&connectionCollation=utf8mb4_unicode_ci"
                    + "&serverTimezone=UTC";

            hc.setJdbcUrl(jdbcUrl);
            hc.setUsername(user);
            hc.setPassword(pass);

            // ***** CRITICAL: HIKARI DRIVER CLASS *****
            hc.setDriverClassName("com.mysql.jdbc.Driver");

            // ***** HIKARI UTF8 BACKUP PROPERTIES *****
            hc.addDataSourceProperty("useUnicode", "true");
            hc.addDataSourceProperty("characterEncoding", "UTF-8");
            hc.addDataSourceProperty("characterSetResults", "UTF-8");

            // ***** HIKARI POOL SETTINGS *****
            hc.setMinimumIdle(10);
            hc.setMaximumPoolSize(20000);
            hc.setAutoCommit(true);

            // ***** PREPARED STATEMENT CACHING *****
            hc.addDataSourceProperty("cachePrepStmts", "true");
            hc.addDataSourceProperty("prepStmtCacheSize", "250");
            hc.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");

            ds = new HikariDataSource(hc);

            System.out.println("✅ Hikari DS created with FULL UTF-8 support: " + jdbcUrl);
            logger.info("✅ Hikari DS ready - UTF-8 enabled");
        } catch (Exception e) {
            System.err.println("❌ Config failed: " + e.getMessage());
            e.printStackTrace();
        }
    }
}