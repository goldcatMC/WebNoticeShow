package com.goldcat;

import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

public class readYml {

    public static String webUrl;
    public static boolean debug;
    public static String word;


    static {
        InputStream inputStream = readYml.class
                .getClassLoader()
                .getResourceAsStream("config.yml");
        if (inputStream == null) {
            Logger.error("配置文件读取异常");
            System.exit(1);
        }
        Yaml yaml = new Yaml();
        Map<String, Object> config = yaml.load(inputStream);
        Map<String, Object> serverConfig = (Map<String, Object>) config.get("ServerConfig");
        Map<String, Object> webConfig = (Map<String, Object>) serverConfig.get("WebConfig");
        Map<String, Object> debugMode = (Map<String, Object>) serverConfig.get("DebugMode");
        Map<String, Object> keyword = (Map<String, Object>) serverConfig.get("KeyWord");

        webUrl = webConfig.get("WebUrl").toString();
        debug = (boolean) debugMode.get("debug");
        word = (String) keyword.get("word");
    }
}
