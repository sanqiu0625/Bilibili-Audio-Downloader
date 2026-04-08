package com.bilidown.parser;

import com.bilidown.core.model.AudioQuality;
import com.bilidown.core.model.AudioStream;
import com.bilidown.core.model.VideoInfo;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class VideoParser {

    private static final Logger log = LoggerFactory.getLogger(VideoParser.class);

    private static final String VIEW_API = "https://api.bilibili.com/x/web-interface/view?bvid=%s";
    private static final String PLAYURL_API = "https://api.bilibili.com/x/player/wbi/playurl?%s";

    private static final Pattern BV_PATTERN = Pattern.compile("BV[a-zA-Z0-9]+");
    private static final Pattern AV_PATTERN = Pattern.compile("av(\\d+)");

    @Autowired
    private BilibiliApiClient apiClient;

    /**
     * 从URL中提取BV号
     */
    public String extractBvid(String url) {
        if (url == null || url.trim().isEmpty()) return null;
        url = url.trim();
        Matcher bvMatcher = BV_PATTERN.matcher(url);
        if (bvMatcher.find()) return bvMatcher.group();
        return null;
    }

    /**
     * 解析视频信息（标题、UP主、分P列表等）
     */
    public VideoInfo parseVideoInfo(String bvid) throws IOException {
        String url = String.format(VIEW_API, bvid);
        JsonObject json = apiClient.getJson(url);
        int code = json.get("code").getAsInt();
        if (code != 0) {
            String msg = json.has("message") ? json.get("message").getAsString() : "Unknown error";
            throw new IOException("Bilibili API error " + code + ": " + msg);
        }
        JsonObject data = json.getAsJsonObject("data");
        VideoInfo info = new VideoInfo();
        info.setBvid(data.get("bvid").getAsString());
        info.setAid(data.get("aid").getAsLong());
        info.setTitle(data.get("title").getAsString());
        info.setCoverUrl(data.has("pic") ? data.get("pic").getAsString() : "");
        info.setDescription(data.has("desc") ? data.get("desc").getAsString() : "");
        info.setDuration(data.has("duration") ? data.get("duration").getAsInt() : 0);

        JsonObject owner = data.getAsJsonObject("owner");
        if (owner != null) {
            info.setAuthor(owner.get("name").getAsString());
            info.setAuthorMid(owner.get("mid").getAsLong());
        }

        List<VideoInfo.PageInfo> pages = new ArrayList<>();
        JsonArray pageArray = data.getAsJsonArray("pages");
        if (pageArray != null) {
            for (JsonElement el : pageArray) {
                JsonObject p = el.getAsJsonObject();
                VideoInfo.PageInfo page = new VideoInfo.PageInfo();
                page.setCid(p.get("cid").getAsLong());
                page.setPart(p.get("page").getAsInt());
                page.setPartTitle(p.get("part").getAsString());
                page.setDuration(p.has("duration") ? p.get("duration").getAsInt() : 0);
                pages.add(page);
            }
        }
        info.setPages(pages);
        return info;
    }

    /**
     * 获取音频流列表（使用DASH格式 fnval=16）
     * 优先选择指定音质，回退到最高可用
     */
    public List<AudioStream> parseAudioStreams(String bvid, long cid) throws IOException {
        String rawParams = "bvid=" + bvid + "&cid=" + cid + "&fnval=16&fnver=0&fourk=1";
        String signedParams = apiClient.signWbi(rawParams);
        String url = String.format(PLAYURL_API, signedParams);
        JsonObject json = apiClient.getJson(url);
        int code = json.get("code").getAsInt();
        if (code != 0) {
            String msg = json.has("message") ? json.get("message").getAsString() : "Unknown error";
            throw new IOException("PlayURL API error " + code + ": " + msg);
        }

        JsonObject data = json.getAsJsonObject("data");
        List<AudioStream> streams = new ArrayList<>();

        if (data.has("dash")) {
            JsonObject dash = data.getAsJsonObject("dash");
            if (dash.has("audio") && !dash.get("audio").isJsonNull()) {
                JsonArray audioArray = dash.getAsJsonArray("audio");
                for (JsonElement el : audioArray) {
                    JsonObject a = el.getAsJsonObject();
                    AudioStream stream = new AudioStream();
                    stream.setId(a.get("id").getAsInt());
                    stream.setBaseUrl(a.get("base_url").getAsString());
                    stream.setBandwidth(a.get("bandwidth").getAsLong());
                    stream.setMimeType(a.has("mime_type") ? a.get("mime_type").getAsString() : "audio/mp4");
                    stream.setCodecs(a.has("codecs") ? a.get("codecs").getAsString() : "");
                    if (a.has("size") && !a.get("size").isJsonNull()) {
                        stream.setSize(a.get("size").getAsLong());
                    }
                    List<String> backups = new ArrayList<>();
                    if (a.has("backup_url") && !a.get("backup_url").isJsonNull()) {
                        JsonArray backupArr = a.getAsJsonArray("backup_url");
                        for (JsonElement b : backupArr) backups.add(b.getAsString());
                    }
                    stream.setBackupUrls(backups);
                    stream.setQuality(mapQuality(stream.getId()));
                    streams.add(stream);
                }
            }
            // Hi-Res flac
            if (dash.has("flac") && !dash.get("flac").isJsonNull()) {
                JsonObject flac = dash.getAsJsonObject("flac");
                if (flac.has("audio") && !flac.get("audio").isJsonNull()) {
                    JsonObject a = flac.getAsJsonObject("audio");
                    AudioStream stream = new AudioStream();
                    stream.setId(a.get("id").getAsInt());
                    stream.setBaseUrl(a.get("base_url").getAsString());
                    stream.setBandwidth(a.get("bandwidth").getAsLong());
                    stream.setMimeType("audio/flac");
                    stream.setCodecs("flac");
                    stream.setQuality(AudioQuality.HIGH);
                    streams.add(stream);
                }
            }
        }
        return streams;
    }

    /**
     * 按指定音质选择最优流，找不到则取带宽最高的
     */
    public AudioStream selectBestStream(List<AudioStream> streams, AudioQuality preferQuality) {
        if (streams == null || streams.isEmpty()) return null;
        for (AudioStream s : streams) {
            if (s.getId() == preferQuality.getCode()) return s;
        }
        return streams.stream().max((a, b) -> Long.compare(a.getBandwidth(), b.getBandwidth())).orElse(null);
    }

    private AudioQuality mapQuality(int id) {
        for (AudioQuality q : AudioQuality.values()) {
            if (q.getCode() == id) return q;
        }
        return AudioQuality.MEDIUM;
    }

    /**
     * 从URL解析分P号（?p=N）
     */
    public int extractPage(String url) {
        Pattern p = Pattern.compile("[?&]p=(\\d+)");
        Matcher m = p.matcher(url);
        return m.find() ? Integer.parseInt(m.group(1)) : 1;
    }
}
