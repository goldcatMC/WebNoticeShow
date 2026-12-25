package com.goldcat;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.embed.swing.JFXPanel;
import javafx.scene.Scene;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;
import netscape.javascript.JSObject;
import javafx.scene.layout.StackPane;
import javafx.scene.control.Button;
import javafx.geometry.Pos;

import javax.swing.*;
import java.awt.*;
import javax.sound.sampled.*;
import java.net.URL;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;


public class Test extends JFrame {

    private static final int POLL_MS = 500;
    private static final int RELOAD_DELAY_MS = 5000;
    private static final int MAX_RELOAD_RETRY = 10;

    /** 诊断开关：启动前 set KW_DEBUG=1 */
    private static final boolean DEBUG = System.getenv("KW_DEBUG") != null;

    private static final SimpleDateFormat TS = new SimpleDateFormat("HH:mm:ss.SSS");
    private static PrintStream fileLog;

    private final JFXPanel fxPanel;
    private final String keyword;
    private final String targetUrl;

    private final WebEngine[] engineRef = new WebEngine[1];
    private final AtomicBoolean keywordActive = new AtomicBoolean(false);
    private final AtomicLong pollCount = new AtomicLong();

    private final ScheduledExecutorService poller =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "keyword-poller");
                t.setDaemon(true);
                return t;
            });

    private volatile boolean disposed = false;
    private int reloadRetry = 0;

    public Test(String keyword, String targetUrl) {
        this.keyword = keyword;
        this.targetUrl = targetUrl;

        setTitle("班级网页，请勿关闭");
        setSize(1000, 700);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {

            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                int choice = JOptionPane.showConfirmDialog(
                        Test.this, "确定要关闭吗?平时建议最小化", "确认",
                        JOptionPane.YES_NO_OPTION);
                if (choice == JOptionPane.YES_OPTION) {
                    dispose();
                }
            }
        });
        setLocationRelativeTo(null);

        fxPanel = new JFXPanel();
        add(fxPanel, BorderLayout.CENTER);

        Platform.runLater(this::initFX);
        startPolling();
    }

    /* ==================== 日志：同时写控制台与 kw-monitor.log ==================== */

    private static void log(String msg) {
        String line = "[" + TS.format(new Date()) + "] " + msg;
        System.out.println(line);
        try {
            if (fileLog == null) {
                fileLog = new PrintStream(new FileOutputStream("WebLogs.txt", true), true, "UTF-8");
            }
            fileLog.println(line);
            fileLog.flush();
        } catch (Exception ignore) {}
    }

    // ==================== JavaFX 初始化 ====================

    @SuppressWarnings({"deprecation", "removal"})
    private void initFX() {
        WebView webView = new WebView();
        WebEngine webEngine = webView.getEngine();
        engineRef[0] = webEngine;

        webEngine.getLoadWorker().stateProperty().addListener((obs, oldS, newS) -> {
            if (newS == Worker.State.SUCCEEDED) {
                reloadRetry = 0;
                log("页面加载成功：" + webEngine.getLocation());
                JSObject window = (JSObject) webEngine.executeScript("window");
                window.setMember("javaBridge", new JavaBridge());
                webEngine.executeScript(buildCheckFunction());
                // 注入后立刻自检一次，确认函数可用
                Object selfTest = null;
                try {
                    selfTest = webEngine.executeScript("typeof window.__kwCheck");
                } catch (Exception e) {
                    selfTest = "executeScript异常: " + e.getMessage();
                }
                log("检测函数注入完成，typeof __kwCheck = " + selfTest);
            } else if (newS == Worker.State.FAILED) {
                if (reloadRetry < MAX_RELOAD_RETRY) {
                    reloadRetry++;
                    log("页面加载失败，" + RELOAD_DELAY_MS + "ms 后重试（第 " + reloadRetry + " 次）");
                    Timer t = new Timer(RELOAD_DELAY_MS, e -> Platform.runLater(() -> {
                        try { engineRef[0].reload(); } catch (Exception ignore) {}
                    }));
                    t.setRepeats(false);
                    t.start();
                } else {
                    log("连续加载失败超过 " + MAX_RELOAD_RETRY + " 次，请检查网络");
                }
            }
        });

        webEngine.load(targetUrl);
        fxPanel.setScene(new Scene(webView, 2000, 800));
    }

    /** 生成注入的 window.__kwCheck：可见文本去空白后包含关键字则返回 'true' */
    private String buildCheckFunction() {
        String escaped = keyword
                .replace("\\", "\\\\")
                .replace("'", "\\'")
                .replace("\r", "\\r")
                .replace("\n", "\\n");
        return "window.__kwCheck = function() {" +
                "  try {" +
                "    var norm = function(s){ return (s || '').replace(/\\s+/g, ''); };" +
                "    var t = document.body ? document.body.innerText : '';" +
                "    return norm(t).indexOf(norm('" + escaped + "')) !== -1 ? 'true' : 'false';" +
                "  } catch(e) { return 'false'; }" +
                "};";
    }

    /* ==================== 轮询 ==================== */

    private void startPolling() {
        poller.scheduleAtFixedRate(() -> {
            if (disposed) return;
            Platform.runLater(() -> {
                WebEngine engine = engineRef[0];
                if (engine == null || disposed) return;
                String result;
                try {
                    Object r = engine.executeScript(
                            "typeof window.__kwCheck === 'function' ? window.__kwCheck() : 'noinject'");
                    result = String.valueOf(r);
                } catch (Exception e) {
                    return; // 页面正在导航 / 未就绪，本轮跳过
                }

                long n = pollCount.incrementAndGet();

                // 诊断模式：每 20 轮（约 10 秒）打印一次状态 + 可见文本长度
                if (DEBUG && n % 20 == 1) {
                    long textLen = -1;
                    try {
                        Object len = engine.executeScript(
                                "document.body ? document.body.innerText.length : -1");
                        textLen = Long.parseLong(String.valueOf(len));
                    } catch (Exception ignore) {}
                    log("[诊断] 第" + n + "轮 result=" + result + " 可见文本长度=" + textLen);
                }

                if ("noinject".equals(result)) return;

                boolean hit = "true".equals(result);
                if (hit && keywordActive.compareAndSet(false, true)) {
                    log("OK:「" + keyword + "」");
                    SwingUtilities.invokeLater(this::restoreWindow);
                } else if (!hit) {
                    keywordActive.set(false);
                }
            });
        }, POLL_MS, POLL_MS, TimeUnit.MILLISECONDS);
    }

    // ==================== 桥接对象 ====================

    public class JavaBridge {
        public void onKeywordFound() {
            SwingUtilities.invokeLater(() -> restoreWindow());
        }
    }

    // ==================== 拉回前台 ====================

    private void restoreWindow() {
        if ((getExtendedState() & Frame.ICONIFIED) != 0) {
            setExtendedState(Frame.NORMAL);
        }
        new NoticeSound();
        setVisible(true);
        setAlwaysOnTop(true);
        NoticeSound.playNotificationSound();
        toFront();
        requestFocus();
        Timer t = new Timer(3000, e -> setAlwaysOnTop(false));
        t.setRepeats(false);
        t.start();
    }



    //==================== 生命周期 ====================

    @Override
    public void dispose() {
        disposed = true;
        poller.shutdownNow();
        super.dispose();
    }

    public static void main(String[] args) {
        final String keyword  = readYml.word;
        final String targetUrl = readYml.webUrl;
        log("==== 启动 · 关键字=「" + keyword + "」· 页面=" + targetUrl + " · 诊断模式=" + DEBUG + " ====");

        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException e) {
            e.printStackTrace();
        }

        SwingUtilities.invokeLater(() -> new Test(keyword, targetUrl).setVisible(true));
    }
}
