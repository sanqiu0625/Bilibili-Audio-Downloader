package com.bilidown.downloader;

import com.bilidown.core.model.AudioFormat;
import com.bilidown.core.model.AudioQuality;
import com.bilidown.core.model.DownloadTask;
import com.bilidown.core.model.TaskStatus;
import com.google.gson.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;

@Service
public class TaskPersistenceService {

    private static final Logger log = LoggerFactory.getLogger(TaskPersistenceService.class);
    private static final Path TASKS_FILE = Paths.get(System.getProperty("user.home"), ".bilidown", "tasks.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public List<DownloadTask> load() {
        List<DownloadTask> list = new ArrayList<>();
        if (!Files.exists(TASKS_FILE)) return list;
        try (Reader r = Files.newBufferedReader(TASKS_FILE)) {
            JsonArray arr = JsonParser.parseReader(r).getAsJsonArray();
            for (JsonElement el : arr) {
                JsonObject o = el.getAsJsonObject();
                DownloadTask t = new DownloadTask(
                        o.get("bvid").getAsString(),
                        o.get("cid").getAsLong(),
                        o.get("title").getAsString(),
                        o.get("author").getAsString()
                );
                t.setStatus(TaskStatus.valueOf(o.get("status").getAsString()));
                t.setProgress(o.get("progress").getAsDouble());
                if (o.has("outputPath") && !o.get("outputPath").isJsonNull())
                    t.setOutputPath(o.get("outputPath").getAsString());
                if (o.has("coverUrl") && !o.get("coverUrl").isJsonNull())
                    t.setCoverUrl(o.get("coverUrl").getAsString());
                if (o.has("errorMessage") && !o.get("errorMessage").isJsonNull())
                    t.setErrorMessage(o.get("errorMessage").getAsString());
                if (o.has("audioFormat") && !o.get("audioFormat").isJsonNull())
                    t.setAudioFormat(AudioFormat.valueOf(o.get("audioFormat").getAsString()));
                if (o.has("audioQuality") && !o.get("audioQuality").isJsonNull())
                    t.setAudioQuality(AudioQuality.valueOf(o.get("audioQuality").getAsString()));
                list.add(t);
            }
            log.info("Loaded {} tasks from {}", list.size(), TASKS_FILE);
        } catch (Exception e) {
            log.warn("Failed to load tasks: {}", e.getMessage());
        }
        return list;
    }

    public void save(List<DownloadTask> tasks) {
        try {
            Files.createDirectories(TASKS_FILE.getParent());
            JsonArray arr = new JsonArray();
            for (DownloadTask t : tasks) {
                TaskStatus s = t.getStatus();
                if (s == TaskStatus.DOWNLOADING || s == TaskStatus.PARSING
                        || s == TaskStatus.CONVERTING || s == TaskStatus.PENDING) continue;
                JsonObject o = new JsonObject();
                o.addProperty("bvid", t.getBvid());
                o.addProperty("cid", t.getCid());
                o.addProperty("title", t.getTitle());
                o.addProperty("author", t.getAuthor());
                o.addProperty("status", s.name());
                o.addProperty("progress", t.getProgress());
                o.addProperty("outputPath", t.getOutputPath());
                o.addProperty("coverUrl", t.getCoverUrl());
                o.addProperty("errorMessage", t.getErrorMessage());
                o.addProperty("audioFormat", t.getAudioFormat() != null ? t.getAudioFormat().name() : null);
                o.addProperty("audioQuality", t.getAudioQuality() != null ? t.getAudioQuality().name() : null);
                arr.add(o);
            }
            try (Writer w = Files.newBufferedWriter(TASKS_FILE)) {
                GSON.toJson(arr, w);
            }
        } catch (Exception e) {
            log.warn("Failed to save tasks: {}", e.getMessage());
        }
    }
}
