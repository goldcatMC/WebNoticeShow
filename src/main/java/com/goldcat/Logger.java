package com.goldcat;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class Logger {

    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // ANSI 颜色码
    private static final String RESET  = "\u001B[0m";
    private static final String RED    = "\u001B[31m";
    private static final String GREEN  = "\u001B[32m";
    private static final String YELLOW = "\u001B[33m";
    private static final String BLUE   = "\u001B[34m";
    private static final String CYAN   = "\u001B[36m";

    // 是否启用颜色（可通过系统属性关闭：-Dlogger.color=false）
    private static final boolean COLOR_ENABLED =
            !"false".equalsIgnoreCase(System.getProperty("logger.color", "true"));

    public static void info(String msg) {
        print("INFO", msg, GREEN);
    }

    public static void warn(String msg) {
        print("WARN", msg, YELLOW);
    }

    public static void error(String msg) {
        print("ERROR", msg, RED);
    }

    public static void error(String msg, Throwable e) {
        print("ERROR", msg + " - " + e.getMessage(), RED);
        e.printStackTrace();
    }

    public static void debug(String msg) {
        print("DEBUG", msg, CYAN);
    }

    private static void print(String level, String msg, String color) {
        String timestamp = LocalDateTime.now().format(FORMATTER);
        if (COLOR_ENABLED) {
            System.out.println(color + "[" + timestamp + "] [" + level + "] : " + msg + RESET);
        } else {
            System.out.println("[" + timestamp + "] [" + level + "] : " + msg);
        }
    }
}