package com.bilidown.core.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;

@Service
public class ConfigPersistenceService {

    private static final Logger log = LoggerFactory.getLogger(ConfigPersistenceService.class);

    private static final Path CONFIG_DIR  = Paths.get(System.getProperty("user.home"), ".bilidown");
    private static final Path CONFIG_FILE = CONFIG_DIR.resolve("config.properties");

    public Properties load() {
        Properties props = new Properties();
        if (Files.exists(CONFIG_FILE)) {
            try (InputStream in = Files.newInputStream(CONFIG_FILE)) {
                props.load(in);
                log.info("Loaded config from {}", CONFIG_FILE);
            } catch (IOException e) {
                log.warn("Failed to load config: {}", e.getMessage());
            }
        }
        return props;
    }

    public void save(AppConfig cfg) {
        Properties props = new Properties();
        props.setProperty("bilidown.download.path",    cfg.getDownloadPath());
        props.setProperty("bilidown.download.threads", String.valueOf(cfg.getDownloadThreads()));
        props.setProperty("bilidown.download.retry",   String.valueOf(cfg.getMaxRetry()));
        props.setProperty("bilidown.audio.quality",    cfg.getAudioQuality().name());
        props.setProperty("bilidown.audio.format",     cfg.getAudioFormat().name());
        props.setProperty("bilidown.ffmpeg.path",      cfg.getFfmpegPath());
        String cookie = cfg.getCookie();
        props.setProperty("bilidown.cookie", cookie != null ? cookie : "");

        try {
            Files.createDirectories(CONFIG_DIR);
            try (OutputStream out = Files.newOutputStream(CONFIG_FILE)) {
                props.store(out, "BiliDown configuration");
            }
            log.info("Config saved to {}", CONFIG_FILE);
        } catch (IOException e) {
            log.error("Failed to save config: {}", e.getMessage());
        }
    }
}
