package dev.xiaoye.doraemon.client.orchestra;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.xiaoye.doraemon.orchestra.TrackMetadata;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MusicLinkResolver {
    private static final Pattern URL = Pattern.compile("https?://[^\\s<>\"']+");
    private static final Pattern ID = Pattern.compile("(?:[?&#]id=|/song/)([0-9]{1,18})(?:[^0-9]|$)");
    private static final HttpClient SHORT_HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(8)).build();
    private MusicLinkResolver() {}

    public static CompletableFuture<TrackMetadata> resolve(String sharedText) {
        Matcher matcher = URL.matcher(sharedText);
        if (!matcher.find()) return CompletableFuture.failedFuture(new IllegalArgumentException("请粘贴网易云歌曲分享链接"));
        URI uri;
        try { uri = URI.create(matcher.group().replaceAll("[，。；！）】,)]+$", "")); }
        catch (IllegalArgumentException e) { return CompletableFuture.failedFuture(new IllegalArgumentException("分享链接无效")); }
        if (!allowed(uri)) return CompletableFuture.failedFuture(new IllegalArgumentException("只支持网易云音乐歌曲链接"));
        if (uri.getHost().equalsIgnoreCase("163cn.tv")) {
            return shortLink(uri, 0);
        }
        try { return metadata(id(uri)); }
        catch (IllegalArgumentException e) { return CompletableFuture.failedFuture(e); }
    }
    private static CompletableFuture<TrackMetadata> shortLink(URI uri, int hops) {
        if (hops > 3 || !allowed(uri))
            return CompletableFuture.failedFuture(new IllegalArgumentException("短链接未指向网易云歌曲"));
        if (!uri.getHost().equalsIgnoreCase("163cn.tv")) return metadata(id(uri));
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                .header("User-Agent", "Mozilla/5.0").GET().build();
        return SHORT_HTTP.sendAsync(request, HttpResponse.BodyHandlers.discarding()).thenCompose(response -> {
            if (response.statusCode() < 300 || response.statusCode() >= 400)
                return CompletableFuture.failedFuture(new IllegalArgumentException("网易云短链接未跳转到歌曲"));
            String location = response.headers().firstValue("Location").orElse("");
            if (location.isBlank()) return CompletableFuture.failedFuture(new IllegalArgumentException("短链接没有跳转地址"));
            return shortLink(uri.resolve(location), hops + 1);
        });
    }
    private static boolean allowed(URI uri) {
        String host = uri.getHost();
        return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())) && host != null &&
                (host.equalsIgnoreCase("music.163.com") || host.equalsIgnoreCase("y.music.163.com")
                        || host.equalsIgnoreCase("163cn.tv"));
    }
    private static long id(URI uri) {
        Matcher matcher = ID.matcher(uri.toString());
        if (!matcher.find()) throw new IllegalArgumentException("链接中没有歌曲 ID");
        return Long.parseLong(matcher.group(1));
    }
    public static CompletableFuture<TrackMetadata> metadata(long id) {
        if (id <= 0) return CompletableFuture.failedFuture(new IllegalArgumentException("歌曲 ID 无效"));
        String url = "https://music.163.com/api/song/detail/?id=" + id + "&ids=%5B" + id + "%5D";
        return NetEaseSession.get().getJson(url).thenApply(json -> {
            JsonArray songs = json.getAsJsonArray("songs");
            if (songs == null || songs.isEmpty()) throw new IllegalArgumentException("未找到歌曲信息");
            JsonObject song = songs.get(0).getAsJsonObject();
            String artist = "";
            JsonArray artists = song.has("artists") ? song.getAsJsonArray("artists") : song.getAsJsonArray("ar");
            if (artists != null) for (int i = 0; i < artists.size(); i++) {
                if (i > 0) artist += " / "; artist += artists.get(i).getAsJsonObject().get("name").getAsString();
            }
            int seconds = (int) Math.max(1, (song.has("duration") ? song.get("duration").getAsLong()
                    : song.get("dt").getAsLong()) / 1000);
            TrackMetadata track = new TrackMetadata(id, song.get("name").getAsString(), artist, seconds);
            if (!track.valid()) throw new IllegalArgumentException("歌曲信息无效或时长过长");
            return track;
        });
    }
    public static CompletableFuture<URI> playableUrl(long id) {
        return playableUrl(id, "higher").thenCompose(stream -> stream != null ? CompletableFuture.completedFuture(stream)
                : playableUrl(id, "standard").thenApply(fallback -> {
                    if (fallback == null) throw new IllegalStateException("当前网易云账号无此歌曲的完整播放权限，或未提供 MP3 音频");
                    return fallback;
                }));
    }
    private static CompletableFuture<URI> playableUrl(long id, String level) {
        String url = "https://music.163.com/api/song/enhance/player/url/v1?encodeType=mp3&ids=%5B"
                + id + "%5D&level=" + level;
        return NetEaseSession.get().getJson(url).thenApply(json -> {
            JsonArray array = json.getAsJsonArray("data");
            if (array == null || array.isEmpty()) return null;
            JsonObject song = array.get(0).getAsJsonObject();
            if (!song.has("url") || song.get("url").isJsonNull() || song.has("code") && song.get("code").getAsInt() != 200)
                return null;
            if (song.has("freeTrialInfo") && !song.get("freeTrialInfo").isJsonNull()) return null;
            if (song.has("type") && !song.get("type").isJsonNull()
                    && !"mp3".equalsIgnoreCase(song.get("type").getAsString())) return null;
            URI stream = URI.create(song.get("url").getAsString());
            String host = stream.getHost();
            if (host == null || !(host.equalsIgnoreCase("music.126.net")
                    || host.toLowerCase(java.util.Locale.ROOT).endsWith(".music.126.net"))
                    || !("https".equals(stream.getScheme()) || "http".equals(stream.getScheme())))
                throw new IllegalStateException("播放地址来自未知服务器");
            return stream;
        });
    }
}
