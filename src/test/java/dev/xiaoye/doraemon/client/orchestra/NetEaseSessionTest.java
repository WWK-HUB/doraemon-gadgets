package dev.xiaoye.doraemon.client.orchestra;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;

class NetEaseSessionTest {
    @Test void logoutRejectsAnAlreadyInFlightSuccessfulLogin() {
        ControlledHttp http = new ControlledHttp(); NetEaseSession session = new NetEaseSession(http);
        var qr = session.newQr(); http.complete("{\"unikey\":\"first\"}"); assertEquals("first", qr.join().key());
        var login = session.poll("first"); session.logout();
        http.complete("{\"code\":803,\"cookie\":\"MUSIC_U=secret; NMTID=token\"}");
        assertInstanceOf(CancellationException.class, assertThrows(CompletionException.class, login::join).getCause());
        assertFalse(session.loggedIn()); assertFalse(session.cookieHeader().contains("secret"));
    }
    @Test void replacedQrCannotInstallAnOlderLoginSession() {
        ControlledHttp http = new ControlledHttp(); NetEaseSession session = new NetEaseSession(http);
        var first = session.newQr(); http.complete("{\"unikey\":\"first\"}"); first.join();
        var oldLogin = session.poll("first"); var second = session.newQr();
        http.complete("{\"code\":803,\"cookie\":\"MUSIC_U=old\"}");
        assertInstanceOf(CancellationException.class, assertThrows(CompletionException.class, oldLogin::join).getCause()); assertFalse(session.loggedIn());
        http.complete("{\"unikey\":\"second\"}"); second.join();
        var login = session.poll("second"); http.complete("{\"code\":803,\"cookie\":\"MUSIC_U=current\"}");
        assertEquals(803, login.join()); assertTrue(session.loggedIn()); assertTrue(session.cookieHeader().contains("current"));
    }
    @Test void closingQrPreservesExistingCookiesButRejectsPendingGeneration() {
        ControlledHttp http = new ControlledHttp(); NetEaseSession session = new NetEaseSession(http);
        var qr = session.newQr(); session.cancelQr(); http.complete("{\"unikey\":\"closed\"}");
        assertInstanceOf(CancellationException.class, assertThrows(CompletionException.class, qr::join).getCause()); assertFalse(session.loggedIn());
        assertThrows(CancellationException.class, () -> session.poll("closed").join());
    }
    private static final class ControlledHttp extends HttpClient {
        private final Queue<CompletableFuture<HttpResponse<String>>> pending = new ArrayDeque<>();
        void complete(String body) { pending.remove().complete(new Response(body)); }
        @Override public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest request, HttpResponse.BodyHandler<T> handler) {
            var result = new CompletableFuture<HttpResponse<String>>(); pending.add(result);
            return (CompletableFuture)result;
        }
        @Override public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest r, HttpResponse.BodyHandler<T> h, HttpResponse.PushPromiseHandler<T> p) { return sendAsync(r,h); }
        @Override public <T> HttpResponse<T> send(HttpRequest r, HttpResponse.BodyHandler<T> h) { throw new UnsupportedOperationException(); }
        @Override public Optional<CookieHandler> cookieHandler() { return Optional.empty(); }
        @Override public Optional<Duration> connectTimeout() { return Optional.empty(); }
        @Override public Redirect followRedirects() { return Redirect.NEVER; }
        @Override public Optional<ProxySelector> proxy() { return Optional.empty(); }
        @Override public SSLContext sslContext() { throw new UnsupportedOperationException(); }
        @Override public SSLParameters sslParameters() { return new SSLParameters(); }
        @Override public Optional<Authenticator> authenticator() { return Optional.empty(); }
        @Override public Version version() { return Version.HTTP_1_1; }
        @Override public Optional<Executor> executor() { return Optional.empty(); }
    }
    private record Response(String body) implements HttpResponse<String> {
        @Override public int statusCode() { return 200; }
        @Override public HttpRequest request() { return HttpRequest.newBuilder(URI.create("https://music.163.com/")).build(); }
        @Override public Optional<HttpResponse<String>> previousResponse() { return Optional.empty(); }
        @Override public HttpHeaders headers() { return HttpHeaders.of(Map.of(), (k,v)->true); }
        @Override public Optional<SSLSession> sslSession() { return Optional.empty(); }
        @Override public URI uri() { return URI.create("https://music.163.com/"); }
        @Override public HttpClient.Version version() { return HttpClient.Version.HTTP_1_1; }
    }
}
