package com.zhishiku.module.douyin.client;

import com.zhishiku.common.exception.BizException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;

/**
 * 不需要浏览器的抖音 HTTP 操作：解析短链接、下载封面与视频
 */
@Slf4j
@Component
public class DouyinHttp {

    public static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36";

    private final HttpClient noRedirect = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.ALWAYS).build();

    /**
     * 主页链接 / 分享口令 → sec_user_id
     */
    public String resolveSecUserId(String input) {
        String url = DouyinParser.extractUrl(input);
        String sec = DouyinParser.parseSecUserId(url);
        if (sec != null) {
            return com.zhishiku.common.util.TextLimits.identifier(sec, 128, "博主标识");
        }
        if (url.startsWith("http")) {
            // 短链接（v.douyin.com）跟一次跳转拿真实地址
            for (int i = 0; i < 3 && sec == null; i++) {
                String location = redirectLocation(url);
                if (location == null) {
                    break;
                }
                url = location;
                sec = DouyinParser.parseSecUserId(url);
            }
        }
        if (sec == null) {
            throw new BizException("无法识别博主主页链接，请在抖音 App 里打开博主主页 → 分享 → 复制链接后粘贴");
        }
        return com.zhishiku.common.util.TextLimits.identifier(sec, 128, "博主标识");
    }

    public String resolveAwemeId(String input) {
        String url = DouyinParser.extractUrl(input);
        for (int i = 0; i < 6; i++) {
            String id = DouyinParser.parseAwemeId(url);
            if (id != null) return id;
            URI uri;
            try { uri = URI.create(url); } catch (IllegalArgumentException e) { break; }
            if (!DouyinParser.isDouyinUrl(uri)) break;
            String location = redirectLocation(url);
            if (location == null) break;
            url = uri.resolve(location).toString();
        }
        throw new BizException("无法识别作品链接，请复制抖音视频或图文作品的分享链接");
    }

    /** 直接转发媒体流，不写入磁盘；保留 Range 以支持拖动播放进度。 */
    public HttpResponse<InputStream> openMedia(List<String> urls, String range) {
        if (range != null && !range.matches("bytes=(?:\\d+-\\d*|-\\d+)")) throw new BizException("无效的播放范围");
        for (String url : urls) {
            try {
                URI uri = URI.create(url);
                if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) continue;
                HttpRequest.Builder request = HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(3))
                        .header("User-Agent", UA).header("Referer", "https://www.douyin.com/");
                if (range != null) request.header("Range", range);
                HttpResponse<InputStream> response = http.send(request.GET().build(), HttpResponse.BodyHandlers.ofInputStream());
                String type = response.headers().firstValue("Content-Type").orElse("application/octet-stream").toLowerCase(java.util.Locale.ROOT);
                boolean mediaType = type.startsWith("video/") || type.startsWith("audio/") || type.startsWith("image/") || type.startsWith("application/octet-stream");
                if (response.statusCode() == 416 || ((response.statusCode() == 200 || response.statusCode() == 206) && mediaType)) return response;
                response.body().close();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BizException("在线播放已取消");
            } catch (IOException | IllegalArgumentException e) {
                log.debug("读取在线媒体失败：{}", e.getClass().getSimpleName());
            }
        }
        return null;
    }

    /**
     * 依次尝试候选地址下载到 target，成功返回 true
     *
     * @param minBytes 小于该大小视为失败（防止下到错误页）
     */
    public boolean download(List<String> urls, Path target, long minBytes) {
        for (String u : urls) {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(u))
                        .timeout(Duration.ofMinutes(5))
                        .header("User-Agent", UA)
                        .header("Referer", "https://www.douyin.com/")
                        .GET().build();
                HttpResponse<InputStream> resp = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
                if (resp.statusCode() != 200) {
                    resp.body().close();
                    log.debug("下载失败 {}：{}", resp.statusCode(), u);
                    continue;
                }
                Files.createDirectories(target.getParent());
                Path tmp = target.resolveSibling(target.getFileName() + ".part");
                try (InputStream in = resp.body()) {
                    Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
                }
                if (Files.size(tmp) < minBytes) {
                    Files.deleteIfExists(tmp);
                    continue;
                }
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                return true;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            } catch (IOException | IllegalArgumentException e) {
                log.debug("下载出错 {}：{}", u, e.getMessage());
            }
        }
        return false;
    }

    private String redirectLocation(String url) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("User-Agent", UA)
                    .GET().build();
            HttpResponse<Void> resp = noRedirect.send(req, HttpResponse.BodyHandlers.discarding());
            return resp.headers().firstValue("location").orElse(null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (IOException | IllegalArgumentException e) {
            log.warn("解析短链接失败 {}：{}", url, e.getMessage());
            return null;
        }
    }
}
