package com.oneplus.countdownwidget;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 统一编排：抓取公众号 HTML -> 转换为高保真 Markdown -> 转存图片到 Memos -> 创建 Memo -> 回写状态。
 */
public final class MemosSyncManager {

    private static final int MAX_IMAGES_PER_ARTICLE = 30;
    private static final Set<String> IN_FLIGHT_URLS = ConcurrentHashMap.newKeySet();

    public interface Callback {
        void onComplete(boolean success, String message);
    }

    private MemosSyncManager() {
    }

    public static void syncItemAsync(final Context context, final SharedItem item, final Callback callback) {
        final Context appContext = context.getApplicationContext();
        final String dedupKey = item.hasUrl() ? SharedItemParser.normalizeWeChatUrl(item.url) : "";
        if (!dedupKey.isEmpty() && !IN_FLIGHT_URLS.add(dedupKey)) {
            if (callback != null) {
                callback.onComplete(false, "该链接正在采集中，请勿重复提交");
            }
            return;
        }
        SharedItemStore.updateSyncStatus(appContext, item.id, SharedItem.SYNC_SYNCING, "同步中…", "");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    MemosClient.CreateResult result = syncItemBlocking(appContext, item);
                    SharedItemStore.updateSyncStatus(
                            appContext,
                            item.id,
                            result.success ? SharedItem.SYNC_SYNCED : SharedItem.SYNC_FAILED,
                            result.message,
                            result.memoName
                    );
                    if (callback != null) {
                        callback.onComplete(result.success, result.message);
                    }
                } finally {
                    if (!dedupKey.isEmpty()) {
                        IN_FLIGHT_URLS.remove(dedupKey);
                    }
                }
            }
        }).start();
    }

    public static MemosClient.CreateResult syncItemBlocking(Context context, SharedItem item) {
        final MemosConfig config = MemosPreferences.load(context);
        if (!config.isConfigured()) {
            return new MemosClient.CreateResult(false, "", "未配置 Memos 服务器地址或 Token");
        }
        if (!item.hasUrl()) {
            return new MemosClient.CreateResult(false, "", "该条目不包含链接");
        }

        final String targetUrl = SharedItemParser.normalizeWeChatUrl(item.url);
        String tagLine = buildTagLine(config.tags, item.type);
        final List<MemosClient.ResourceRef> uploadedResources = new ArrayList<>();
        final boolean[] imageRateLimited = new boolean[] { false };

        String title = item.title;
        String author = SharedItemParser.TYPE_WECHAT_VIDEO.equals(item.type) ? "微信视频号" : "微信公众号";
        String publishTime = "";
        String bodyMarkdown = "";
        String extraNote = "";

        if (SharedItemParser.TYPE_WECHAT_ARTICLE.equals(item.type)) {
            try {
                String html = WeChatArticleFetcher.fetchHtml(targetUrl);
                WeChatHtmlToMarkdown.Article article = WeChatHtmlToMarkdown.extractArticle(html, targetUrl);
                if (!article.title.isEmpty()) {
                    title = article.title;
                }
                if (!article.author.isEmpty()) {
                    author = article.author;
                }
                publishTime = article.publishTime;

                if (article.blockedByCaptcha) {
                    extraNote = "> ⚠️ 微信触发安全验证，仅保存了文章标题与链接。";
                } else if (!article.bodyHtml.isEmpty()) {
                    final int[] imgCounter = new int[] { 0 };
                    bodyMarkdown = WeChatHtmlToMarkdown.htmlToMarkdown(
                            article.bodyHtml,
                            new WeChatHtmlToMarkdown.ImageResolver() {
                                @Override
                                public String resolve(String originalUrl) {
                                    if (!config.uploadImages || imageRateLimited[0]) {
                                        return originalUrl;
                                    }
                                    if (imgCounter[0] >= MAX_IMAGES_PER_ARTICLE) {
                                        return originalUrl;
                                    }
                                    if (imgCounter[0] > 0) {
                                        try {
                                            Thread.sleep(350L);
                                        } catch (InterruptedException ignored) {
                                            Thread.currentThread().interrupt();
                                        }
                                    }
                                    imgCounter[0]++;
                                    WeChatArticleFetcher.ImageData img =
                                            WeChatArticleFetcher.downloadImage(originalUrl, imgCounter[0]);
                                    if (img == null) {
                                        return originalUrl;
                                    }
                                    MemosClient.UploadResult upRes = MemosClient.uploadResourceDetailed(
                                            config, img.bytes, img.filename, img.mimeType);
                                    if (upRes.rateLimited) {
                                        // 触发限流后立即熔断后续图片上传，保留原图链接并让窗口冷却后发正文
                                        imageRateLimited[0] = true;
                                        return originalUrl;
                                    }
                                    if (upRes.ref != null && upRes.ref.markdownUrl != null
                                            && !upRes.ref.markdownUrl.isEmpty()) {
                                        uploadedResources.add(upRes.ref);
                                        return upRes.ref.markdownUrl;
                                    }
                                    return originalUrl;
                                }
                            }
                    );
                } else {
                    extraNote = "> 未解析到正文容器，已保存标题与原文链接。";
                }

                // 追加从公众号脚本中提取出的原生视频直链（不下载，直接链接；跳过正文已出现的重复链接）
                if (!article.videoUrls.isEmpty()) {
                    StringBuilder vidBlock = new StringBuilder();
                    int idx = 1;
                    for (String vUrl : article.videoUrls) {
                        if (bodyMarkdown != null && bodyMarkdown.contains(vUrl)) {
                            continue;
                        }
                        if (vidBlock.length() == 0) {
                            vidBlock.append("## 文中视频链接\n\n");
                        }
                        vidBlock.append("- [🎬 观看视频 ").append(idx++).append("](").append(vUrl).append(")\n");
                    }
                    if (vidBlock.length() > 0) {
                        vidBlock.append("\n> 提示：微信视频直链可能有时效性，如无法播放请点击顶部原文链接在微信内观看。");
                        bodyMarkdown = bodyMarkdown.isEmpty()
                                ? vidBlock.toString()
                                : (bodyMarkdown + "\n\n" + vidBlock.toString());
                    }
                }
            } catch (Exception e) {
                extraNote = "> 抓取正文失败（" + e.getMessage() + "），已保存标题与原文链接。";
            }
        } else if (SharedItemParser.TYPE_WECHAT_VIDEO.equals(item.type)) {
            SphMetaParser.Meta meta = SphParserClient.resolve(config, targetUrl);
            if (!meta.videoUrl.isEmpty()) {
                SharedItemStore.updateSyncResult(
                        context, item.id, SharedItem.SYNC_SYNCING,
                        "已解析无水印直链，正在发往 Memos…", "", meta.videoUrl);
            }
            if (!meta.title.isEmpty()) {
                title = meta.title;
            }
            if (!meta.author.isEmpty()) {
                author = meta.author;
            }
            String savedCoverUrl = "";
            if (!meta.coverUrl.isEmpty() && config.uploadImages) {
                WeChatArticleFetcher.ImageData coverImg =
                        WeChatArticleFetcher.downloadImage(meta.coverUrl, 1);
                if (coverImg != null) {
                    MemosClient.UploadResult upRes = MemosClient.uploadResourceDetailed(
                            config, coverImg.bytes, coverImg.filename, coverImg.mimeType);
                    if (upRes.ref != null && upRes.ref.markdownUrl != null && !upRes.ref.markdownUrl.isEmpty()) {
                        uploadedResources.add(upRes.ref);
                        savedCoverUrl = upRes.ref.markdownUrl;
                    }
                }
            }
            bodyMarkdown = SphMetaParser.buildVideoBodyMarkdown(meta, item.text, savedCoverUrl);
            if (bodyMarkdown.isEmpty()) {
                bodyMarkdown = "点击上方原文链接在微信中观看视频号内容。";
            }

            if (imageRateLimited[0]) {
                try {
                    Thread.sleep(3000L);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
            String markdown = WeChatHtmlToMarkdown.composeMemoMarkdown(
                    title, author, publishTime, targetUrl, bodyMarkdown, tagLine);
            MemosClient.CreateResult result = MemosClient.createMemo(config, markdown, uploadedResources);
            if (result.success) {
                if (!meta.videoUrl.isEmpty()) {
                    return new MemosClient.CreateResult(true, result.memoName, "已发送视频号（含无水印直链）");
                }
                if (!config.hasSphParser()) {
                    return new MemosClient.CreateResult(true, result.memoName,
                            "已发送视频号（未配置 8787 解析服务，仅保存原文链接）");
                }
                if (!meta.sourceNote.isEmpty()) {
                    return new MemosClient.CreateResult(true, result.memoName,
                            "已发送视频号（无直链：" + meta.sourceNote + "）");
                }
                return new MemosClient.CreateResult(true, result.memoName,
                        "已发送视频号（服务端未返回无水印直链）");
            }
            return result;
        }

        if (bodyMarkdown.isEmpty() && !extraNote.isEmpty()) {
            bodyMarkdown = extraNote;
        } else if (!extraNote.isEmpty()) {
            bodyMarkdown = extraNote + "\n\n" + bodyMarkdown;
        }

        if (imageRateLimited[0]) {
            try {
                Thread.sleep(3000L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }

        String markdown = WeChatHtmlToMarkdown.composeMemoMarkdown(
                title, author, publishTime, targetUrl, bodyMarkdown, tagLine);
        MemosClient.CreateResult result = MemosClient.createMemo(config, markdown, uploadedResources);
        if (result.success) {
            if (imageRateLimited[0]) {
                return new MemosClient.CreateResult(true, result.memoName,
                        "已发送（转存 " + uploadedResources.size() + " 张图，其余触发限流保留原链）");
            }
            if (!uploadedResources.isEmpty()) {
                return new MemosClient.CreateResult(true, result.memoName,
                        "已发送（含 " + uploadedResources.size() + " 张图片）");
            }
        }
        return result;
    }

    private static String buildTagLine(String baseTags, String type) {
        StringBuilder sb = new StringBuilder();
        if (baseTags != null && !baseTags.trim().isEmpty()) {
            sb.append(baseTags.trim());
        }
        String typeTag = SharedItemParser.TYPE_WECHAT_VIDEO.equals(type) ? "#视频号" : "#公众号";
        if (sb.indexOf(typeTag) < 0) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(typeTag);
        }
        return sb.toString();
    }
}
