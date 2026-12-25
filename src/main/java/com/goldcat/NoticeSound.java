package com.goldcat;
import javax.sound.sampled.*;
import java.net.URL;

public class NoticeSound {
    public static void playNotificationSound() {
        try {
            URL soundUrl = NoticeSound.class.getResource("/notice.wav");
            if (soundUrl == null) {
                System.out.println("声音文件未找到");
                return;
            }
            // 用独立线程播放，避免阻塞 EDT
            new Thread(() -> {
                try (AudioInputStream ais = AudioSystem.getAudioInputStream(soundUrl)) {
                    Clip clip = AudioSystem.getClip();
                    clip.open(ais);
                    clip.start();
                } catch (Exception e) {
                    System.out.println("声音播放失败: " + e.getMessage());
                }
            }, "sound-player").start();
        } catch (Exception e) {
            System.out.println("声音加载失败: " + e.getMessage());
        }
    }
}
