package com.bilidown.ffmpeg;

import com.bilidown.core.config.AppConfig;
import com.bilidown.core.model.AudioFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Service
public class FFmpegService {

    private static final Logger log = LoggerFactory.getLogger(FFmpegService.class);

    @Autowired
    private AppConfig appConfig;

    @PostConstruct
    public void autoDetectBundledFfmpeg() {
        String current = appConfig.getFfmpegPath();
        if (current != null && !current.equals("ffmpeg") && new File(current).exists()) return;
        String bundledProp = System.getProperty("bilidown.ffmpeg.bundled");
        if (bundledProp != null) {
            Path p = Paths.get(bundledProp);
            if (Files.exists(p) && p.toFile().canExecute()) {
                appConfig.setFfmpegPath(p.toString());
                log.info("Using bundled FFmpeg: {}", p);
                return;
            }
        }
        Path appDirFfmpeg = Paths.get(System.getProperty("user.dir"), "ffmpeg");
        if (Files.exists(appDirFfmpeg) && appDirFfmpeg.toFile().canExecute()) {
            appConfig.setFfmpegPath(appDirFfmpeg.toString());
            log.info("Using local FFmpeg: {}", appDirFfmpeg);
        }
    }

    /**
     * 将音频文件转换为目标格式
     * @param inputPath  输入文件（临时 .tmp 或 .m4s）
     * @param outputPath 输出文件路径
     * @param format     目标音频格式
     */
    public void convert(String inputPath, String outputPath, AudioFormat format) throws IOException, InterruptedException {
        File input = new File(inputPath);
        if (!input.exists()) throw new IOException("Input file not found: " + inputPath);

        // 如果目标格式与源格式相同（m4a），直接复制流
        List<String> cmd = buildCommand(inputPath, outputPath, format);
        log.info("FFmpeg command: {}", String.join(" ", cmd));

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Process process = pb.start();

        // 读取输出，防止缓冲区阻塞
        StringBuilder outputLog = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                outputLog.append(line).append("\n");
                log.debug("FFmpeg: {}", line);
            }
        }

        int exitCode = process.waitFor();
        if (exitCode != 0) {
            log.error("FFmpeg failed (exit {}): {}", exitCode, outputLog);
            throw new IOException("FFmpeg conversion failed with exit code " + exitCode);
        }
        log.info("Conversion complete: {}", outputPath);
    }

    private List<String> buildCommand(String input, String output, AudioFormat format) {
        String ffmpeg = appConfig.getFfmpegPath();
        List<String> cmd = new ArrayList<>(Arrays.asList(
                ffmpeg, "-y",          // -y 覆盖输出文件
                "-i", input
        ));

        switch (format) {
            case MP3:
                cmd.addAll(Arrays.asList("-vn", "-acodec", "libmp3lame", "-q:a", "0", output));
                break;
            case AAC:
                cmd.addAll(Arrays.asList("-vn", "-acodec", "aac", "-b:a", "192k", output));
                break;
            case M4A:
                // M4A 用 copy 模式，速度最快（Bilibili音频流本身是m4a/aac）
                cmd.addAll(Arrays.asList("-vn", "-acodec", "copy", output));
                break;
            default:
                cmd.addAll(Arrays.asList("-vn", "-acodec", "libmp3lame", "-q:a", "0", output));
        }
        return cmd;
    }

    /**
     * 检测 ffmpeg 是否可用
     */
    public boolean isAvailable() {
        try {
            ProcessBuilder pb = new ProcessBuilder(appConfig.getFfmpegPath(), "-version");
            pb.redirectErrorStream(true);
            Process p = pb.start();
            p.waitFor();
            return p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 写入 ID3 标签（MP3）
     */
    public void writeId3Tags(String filePath, String title, String artist, String album) throws IOException, InterruptedException {
        String ffmpeg = appConfig.getFfmpegPath();
        String tmpPath = filePath + ".id3tmp";
        List<String> cmd = new ArrayList<>(Arrays.asList(
                ffmpeg, "-y",
                "-i", filePath,
                "-metadata", "title=" + title,
                "-metadata", "artist=" + artist,
                "-metadata", "album=" + (album != null ? album : ""),
                "-acodec", "copy",
                tmpPath
        ));
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Process process = pb.start();
        drainProcess(process);
        int exit = process.waitFor();
        if (exit == 0) {
            new File(filePath).delete();
            new File(tmpPath).renameTo(new File(filePath));
        } else {
            new File(tmpPath).delete();
            log.warn("ID3 tag writing failed for {}", filePath);
        }
    }

    private void drainProcess(Process p) {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            while (br.readLine() != null) {}
        } catch (IOException ignored) {}
    }
}
