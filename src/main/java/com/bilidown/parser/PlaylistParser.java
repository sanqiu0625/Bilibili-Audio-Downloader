package com.bilidown.parser;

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
public class PlaylistParser {

    private static final Logger log = LoggerFactory.getLogger(PlaylistParser.class);

    private static final String SPACE_VIDEOS_API =
            "https://api.bilibili.com/x/space/wbi/arc/search";
    private static final String SERIES_API =
            "https://api.bilibili.com/x/series/archives?series_id=%s&pn=%d&ps=50";
    private static final String SEASON_API =
            "https://api.bilibili.com/x/polymer/web-space/seasons_archives_list?mid=%s&season_id=%s&page_num=%d&page_size=50";
    private static final String COLLECTION_API =
            "https://api.bilibili.com/x/v3/fav/resource/list?media_id=%s&pn=%d&ps=20&keyword=&order=mtime&type=0&tid=0";

    @Autowired
    private BilibiliApiClient apiClient;

    @Autowired
    private VideoParser videoParser;

    public enum PlaylistType {
        SPACE, SERIES, SEASON, FAVORITE, MULTI_PAGE
    }

    public PlaylistType detectType(String url) {
        if (url.contains("space.bilibili.com")) {
            if (url.contains("series")) return PlaylistType.SERIES;
            if (url.contains("channel/collectiondetail") || url.contains("season")) return PlaylistType.SEASON;
            return PlaylistType.SPACE;
        }
        if (url.contains("fav.bilibili.com") || url.contains("favlist")) return PlaylistType.FAVORITE;
        return PlaylistType.MULTI_PAGE;
    }

    public static class SpacePageResult {
        public final List<VideoInfo> videos;
        public final int total;
        public final int pageNum;
        public final int pageSize;
        public SpacePageResult(List<VideoInfo> videos, int total, int pageNum, int pageSize) {
            this.videos = videos;
            this.total = total;
            this.pageNum = pageNum;
            this.pageSize = pageSize;
        }
        public int totalPages() { return (int) Math.ceil((double) total / pageSize); }
    }

    /**
     * 解析UP主空间指定页视频（WBI签名）
     */
    public SpacePageResult parseSpacePage(String mid, int page, int pageSize) throws IOException {
        String rawParams = "mid=" + mid + "&pn=" + page + "&ps=" + pageSize
                + "&order=pubdate&platform=web&web_location=1550101";
        String signedParams = apiClient.signWbi(rawParams);
        String url = SPACE_VIDEOS_API + "?" + signedParams;
        String spaceReferer = "https://space.bilibili.com/" + mid + "/video";
        JsonObject json = apiClient.getJson(url, spaceReferer);
        int code = json.get("code").getAsInt();
        if (code != 0) {
            String msg = json.has("message") ? json.get("message").getAsString() : "";
            if (code == -352) {
                throw new IOException("Bilibili风控拦截（-352）：请在「设置」页面粘贴浏览器Cookie（需包含 SESSDATA、buvid3、bili_jct）后重试");
            }
            throw new IOException("空间视频API返回错误 code=" + code + " msg=" + msg);
        }
        JsonObject data = json.getAsJsonObject("data");
        JsonObject listObj = data.getAsJsonObject("list");
        JsonArray vlist = listObj.getAsJsonArray("vlist");
        List<VideoInfo> result = new ArrayList<>();
        if (vlist != null) {
            for (JsonElement el : vlist) {
                JsonObject v = el.getAsJsonObject();
                VideoInfo info = new VideoInfo();
                info.setBvid(v.get("bvid").getAsString());
                info.setAid(v.get("aid").getAsLong());
                info.setTitle(v.get("title").getAsString());
                info.setAuthor(v.has("author") ? v.get("author").getAsString() : "");
                info.setCoverUrl(v.has("pic") ? v.get("pic").getAsString() : "");
                info.setDuration(v.has("length") ? parseDuration(v.get("length").getAsString()) : 0);
                result.add(info);
            }
        }
        JsonObject pageObj = data.getAsJsonObject("page");
        int total = pageObj.get("count").getAsInt();
        return new SpacePageResult(result, total, page, pageSize);
    }

    /**
     * 解析UP主空间所有视频（全量，供批量入队使用）
     */
    public List<VideoInfo> parseSpaceVideos(String mid) throws IOException {
        List<VideoInfo> result = new ArrayList<>();
        int page = 1;
        final int ps = 50;
        while (true) {
            SpacePageResult r = parseSpacePage(mid, page, ps);
            result.addAll(r.videos);
            if (result.size() >= r.total || r.videos.isEmpty()) break;
            page++;
        }
        return result;
    }

    private int parseDuration(String length) {
        try {
            String[] parts = length.split(":");
            if (parts.length == 2) return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
            if (parts.length == 3) return Integer.parseInt(parts[0]) * 3600
                    + Integer.parseInt(parts[1]) * 60 + Integer.parseInt(parts[2]);
        } catch (Exception ignored) {}
        return 0;
    }

    /**
     * 解析视频系列（series）
     */
    public List<VideoInfo> parseSeriesVideos(String seriesId) throws IOException {
        List<VideoInfo> result = new ArrayList<>();
        int page = 1;
        while (true) {
            String url = String.format(SERIES_API, seriesId, page);
            JsonObject json = apiClient.getJson(url);
            if (json.get("code").getAsInt() != 0) break;
            JsonObject data = json.getAsJsonObject("data");
            JsonArray archives = data.getAsJsonArray("archives");
            if (archives == null || archives.size() == 0) break;
            for (JsonElement el : archives) {
                JsonObject v = el.getAsJsonObject();
                VideoInfo info = new VideoInfo();
                info.setBvid(v.get("bvid").getAsString());
                info.setAid(v.get("aid").getAsLong());
                info.setTitle(v.get("title").getAsString());
                info.setCoverUrl(v.has("pic") ? v.get("pic").getAsString() : "");
                result.add(info);
            }
            JsonObject page_obj = data.getAsJsonObject("page");
            int total = page_obj.get("total").getAsInt();
            int size = page_obj.get("size").getAsInt();
            if (page * size >= total) break;
            page++;
        }
        return result;
    }

    /**
     * 解析合集（season/collection）
     */
    public List<VideoInfo> parseSeasonVideos(String mid, String seasonId) throws IOException {
        List<VideoInfo> result = new ArrayList<>();
        int page = 1;
        while (true) {
            String url = String.format(SEASON_API, mid, seasonId, page);
            JsonObject json = apiClient.getJson(url);
            if (json.get("code").getAsInt() != 0) break;
            JsonObject data = json.getAsJsonObject("data");
            JsonArray archives = data.getAsJsonArray("archives");
            if (archives == null || archives.size() == 0) break;
            for (JsonElement el : archives) {
                JsonObject v = el.getAsJsonObject();
                VideoInfo info = new VideoInfo();
                info.setBvid(v.get("bvid").getAsString());
                info.setAid(v.get("aid").getAsLong());
                info.setTitle(v.get("title").getAsString());
                info.setCoverUrl(v.has("pic") ? v.get("pic").getAsString() : "");
                result.add(info);
            }
            JsonObject meta = data.getAsJsonObject("meta");
            int total = meta.has("total") ? meta.get("total").getAsInt() : 0;
            if (page * 50 >= total) break;
            page++;
        }
        return result;
    }

    /**
     * 解析多P视频的所有分P为独立任务列表
     */
    public List<VideoInfo.PageInfo> parseMultiPage(VideoInfo videoInfo) {
        return videoInfo.getPages() != null ? videoInfo.getPages() : new ArrayList<>();
    }

    /**
     * 从URL中提取UP主mid
     */
    public String extractMid(String url) {
        Pattern p = Pattern.compile("space\\.bilibili\\.com/(\\d+)");
        Matcher m = p.matcher(url);
        return m.find() ? m.group(1) : null;
    }

    /**
     * 从URL中提取系列/合集ID
     */
    public String extractSeriesId(String url) {
        Pattern p = Pattern.compile("[?&]series_id=(\\d+)|/series/(\\d+)");
        Matcher m = p.matcher(url);
        if (m.find()) return m.group(1) != null ? m.group(1) : m.group(2);
        return null;
    }

    public String extractSeasonId(String url) {
        Pattern p = Pattern.compile("[?&]sid=(\\d+)|collectiondetail\\?sid=(\\d+)");
        Matcher m = p.matcher(url);
        if (m.find()) return m.group(1) != null ? m.group(1) : m.group(2);
        return null;
    }
}
