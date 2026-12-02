package io.ghx.vpn.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.GZIPInputStream;

/** 订阅下载：跟着跳转、认 gzip、给个像样的 UA。 */
public final class Downloader {

    private static final String UA = "clash-verge/1.7.7 LitLink/1.0 (Android)";
    private static final int TIMEOUT = 20000;
    private static final int MAX_BYTES = 8 * 1024 * 1024;

    public static final class Result {
        public final String body;
        public final byte[] bytes;
        public final String finalUrl;
        public final int status;

        Result(byte[] bytes, String finalUrl, int status) {
            this.bytes = bytes;
            this.body = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
            this.finalUrl = finalUrl;
            this.status = status;
        }
    }

    private Downloader() {
    }

    public static Result fetch(String url) throws IOException {
        try {
            return fetchFollowing(url);
        } catch (java.net.SocketTimeoutException e) {
            throw new IOException("下载超时（20 秒内没有响应），检查这个地址能否直连");
        } catch (java.net.UnknownHostException e) {
            throw new IOException("域名解析失败，检查网络或这个地址");
        } catch (javax.net.ssl.SSLException e) {
            throw new IOException("HTTPS 握手失败，可能被拦截或证书有问题");
        } catch (java.net.ConnectException e) {
            throw new IOException("连接被拒绝，这个地址可能不可用");
        } catch (DownloadException safe) {
            throw safe;
        } catch (IOException | RuntimeException unsafe) {
            throw new IOException("订阅下载失败；请检查地址与网络 / Subscription download failed");
        }
    }

    private static final class DownloadException extends IOException {
        DownloadException(String message) { super(message); }
    }

    private static Result fetchFollowing(String url) throws IOException {
        String cur = url;
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection c = open(cur);
            try {
                int code = c.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = c.getHeaderField("Location");
                    if (loc == null || loc.length() == 0) throw new DownloadException("跳转缺少 Location");
                    String next = resolve(cur, loc);
                    if ("https".equalsIgnoreCase(new URL(cur).getProtocol()) && !"https".equalsIgnoreCase(new URL(next).getProtocol()))
                        throw new DownloadException("拒绝 HTTPS 降级跳转 / HTTPS downgrade refused");
                    cur = next;
                    continue;
                }
                // Never read or echo an untrusted error body: it can expose URL tokens/secrets.
                if (code < 200 || code >= 300) throw new DownloadException("HTTP " + code);
                return new Result(readBody(c), cur, code);
            } finally { c.disconnect(); }
        }
        throw new IOException("重定向次数过多");
    }

    private static HttpURLConnection open(String url) throws IOException {
        URL parsed = new URL(url);
        if (!("http".equalsIgnoreCase(parsed.getProtocol()) || "https".equalsIgnoreCase(parsed.getProtocol()))
                || parsed.getHost().isEmpty() || parsed.getUserInfo() != null || url.length() > 8192)
            throw new DownloadException("无效的订阅地址 / Invalid subscription URL");
        HttpURLConnection c = (HttpURLConnection) parsed.openConnection();
        c.setConnectTimeout(TIMEOUT);
        c.setReadTimeout(TIMEOUT);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "*/*");
        c.setRequestProperty("Accept-Encoding", "gzip");
        return c;
    }

    private static byte[] readBody(HttpURLConnection c) throws IOException {
        InputStream in = c.getInputStream();
        try {
            String enc = c.getContentEncoding();
            if (enc != null && enc.toLowerCase(java.util.Locale.ROOT).contains("gzip")) in = new GZIPInputStream(in);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            int total = 0;
            while ((n = in.read(buf)) != -1) {
                if (n == 0) continue;
                total += n;
                if (total > MAX_BYTES) throw new DownloadException("订阅过大（超过 8MB）");
                bos.write(buf, 0, n);
            }
            return bos.toByteArray();
        } finally {
            in.close();
        }
    }

    private static String resolve(String base, String loc) {
        try {
            return new URL(new URL(base), loc).toString();
        } catch (IOException e) {
            return loc;
        }
    }

    /** 订阅里常见的订阅用户信息头。 */
   	public static String userInfo(HttpURLConnection c) {
        String up = c.getHeaderField("subscription-userinfo");
        return up == null ? "" : up;
    }
}
