package dev.xiaoye.doraemon.client.orchestra;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** Client-only, memory-only login state. No credential crosses a Minecraft packet. */
public final class NetEaseSession {
    public record Qr(String key, String url) {}
    private static final NetEaseSession INSTANCE = new NetEaseSession();
    private final HttpClient http;
    private final HttpClient publicHttp = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(8)).build();
    private final Map<String, String> cookies = new ConcurrentHashMap<>();
    private long generation;
    private String activeQr = "";
    private NetEaseSession() { this(HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(8)).build()); }
    NetEaseSession(HttpClient http) { this.http = http; }
    public static NetEaseSession get() { return INSTANCE; }
    public HttpClient publicHttp() { return publicHttp; }
    public synchronized boolean loggedIn() { return cookies.containsKey("MUSIC_U"); }
    public synchronized void logout() { generation++; activeQr = ""; cookies.clear(); }
    public synchronized void cancelQr() { generation++; activeQr = ""; }
    public synchronized String cookieHeader() {
        StringBuilder result = new StringBuilder("os=pc; appver=3.1.6");
        cookies.forEach((key, value) -> result.append("; ").append(key).append('=').append(value));
        return result.toString();
    }
    private HttpRequest request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) NeteaseMusicDesktop/3.1.6")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Referer", "https://music.163.com/")
                .header("Cookie", cookieHeader()).GET().build();
    }
    public CompletableFuture<JsonObject> getJson(String url) {
        return http.sendAsync(request(url), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(response -> {
                    if (response.statusCode() < 200 || response.statusCode() >= 300) throw new IllegalStateException("网易云请求失败：HTTP " + response.statusCode());
                    return JsonParser.parseString(response.body()).getAsJsonObject();
                });
    }
    public CompletableFuture<Qr> newQr() {
        final long attempt;
        synchronized (this) { attempt = ++generation; activeQr = ""; }
        String url = "https://music.163.com/api/login/qrcode/unikey?type=3&timestamp=" + System.currentTimeMillis();
        return getJson(url).thenApply(json -> {
            JsonObject data = json.has("data") && json.get("data").isJsonObject() ? json.getAsJsonObject("data") : json;
            String key = data.get("unikey").getAsString();
            if (key.isBlank()) throw new IllegalStateException("网易云未返回登录二维码");
            synchronized (this) {
                if (generation != attempt) throw new java.util.concurrent.CancellationException();
                activeQr = key;
            }
            return new Qr(key, "https://music.163.com/login?codekey=" + URLEncoder.encode(key, StandardCharsets.UTF_8));
        });
    }
    public CompletableFuture<Integer> poll(String key) {
        final long attempt;
        synchronized (this) {
            if (!key.equals(activeQr)) return CompletableFuture.failedFuture(new java.util.concurrent.CancellationException());
            attempt = generation;
        }
        String url = "https://music.163.com/api/login/qrcode/client/login?key="
                + URLEncoder.encode(key, StandardCharsets.UTF_8) + "&type=3&timestamp=" + System.currentTimeMillis();
        return http.sendAsync(request(url), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(response -> {
                    if (response.statusCode() != 200) throw new IllegalStateException("登录状态请求失败");
                    JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
                    int code = json.get("code").getAsInt();
                    synchronized (this) {
                    if (generation != attempt || !key.equals(activeQr)) throw new java.util.concurrent.CancellationException();
                    if (code == 803) {
                        response.headers().allValues("Set-Cookie").forEach(this::takeCookie);
                        if (json.has("cookie") && !json.get("cookie").isJsonNull())
                            for (String part : json.get("cookie").getAsString().split(";")) takeCookie(part);
                        if (!loggedIn()) throw new IllegalStateException("登录成功，但未取得账号会话");
                    }
                    }
                    return code;
                });
    }
    private void takeCookie(String raw) {
        String pair = raw.split(";", 2)[0].trim();
        int equals = pair.indexOf('=');
        if (equals <= 0) return;
        String key = pair.substring(0, equals), value = pair.substring(equals + 1);
        if (key.matches("[A-Za-z0-9_]+") && !value.isBlank()) cookies.put(key, value);
    }
}
