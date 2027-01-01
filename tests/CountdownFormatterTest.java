import com.oneplus.countdownwidget.AlarmFormatter;
import com.oneplus.countdownwidget.BackupCrypto;
import com.oneplus.countdownwidget.CountdownFormatter;
import com.oneplus.countdownwidget.GeelyFormatter;
import com.oneplus.countdownwidget.VersionChecker;
import com.oneplus.countdownwidget.NotifyHubConfig;
import com.oneplus.countdownwidget.SharedItemParser;
import com.oneplus.countdownwidget.WeatherConfig;
import com.oneplus.countdownwidget.WeatherFormatter;
import com.oneplus.countdownwidget.WebDavConfig;
import com.oneplus.countdownwidget.WidgetSizeCalculator;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 纯 Java 单元测试，校验倒计时、当天、已过去及闰年跨年等边界场景。
 */
public class CountdownFormatterTest {

    private static int passed = 0;

    public static void main(String[] args) {
        // 未来多天（跨年）
        CountdownFormatter.Result r1 = CountdownFormatter.format(
                LocalDate.of(2026, 12, 20), LocalDate.of(2027, 1, 1));
        assertEq(12L, r1.daysDiff, "2026-12-20 -> 2027-01-01 diff");
        assertEq(CountdownFormatter.Status.UPCOMING, r1.status, "upcoming status");
        assertEq("还有", r1.statusLabel, "upcoming label");
        assertEq("12", r1.valueText, "upcoming value");
        assertEq("天", r1.unitText, "upcoming unit");
        assertEq("2027-01-01", r1.dateText, "date text");

        // 明天
        CountdownFormatter.Result r2 = CountdownFormatter.format(
                LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1));
        assertEq(1L, r2.daysDiff, "tomorrow diff");
        assertEq("1", r2.valueText, "tomorrow value");

        // 当天
        CountdownFormatter.Result r3 = CountdownFormatter.format(
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 1));
        assertEq(0L, r3.daysDiff, "today diff");
        assertEq(CountdownFormatter.Status.TODAY, r3.status, "today status");
        assertEq("就是今天", r3.statusLabel, "today label");
        assertEq("今天", r3.valueText, "today value");
        assertEq("", r3.unitText, "today unit empty");

        // 昨天（已过去 1 天）
        CountdownFormatter.Result r4 = CountdownFormatter.format(
                LocalDate.of(2027, 1, 2), LocalDate.of(2027, 1, 1));
        assertEq(-1L, r4.daysDiff, "yesterday diff");
        assertEq(CountdownFormatter.Status.PAST, r4.status, "past status");
        assertEq("已过去", r4.statusLabel, "past label");
        assertEq("1", r4.valueText, "past value");
        assertEq("天", r4.unitText, "past unit");

        // 闰年：2028-02-28 -> 2028-03-01 相差 2 天
        long leapDiff = CountdownFormatter.daysBetween(
                LocalDate.of(2028, 2, 28), LocalDate.of(2028, 3, 1));
        assertEq(2L, leapDiff, "leap year diff");

        // 跨两年（含闰年 2028）
        long twoYearDiff = CountdownFormatter.daysBetween(
                LocalDate.of(2026, 12, 20), LocalDate.of(2028, 12, 20));
        assertEq(731L, twoYearDiff, "two year with leap diff");

        // 非法日期回退
        LocalDate fallback = LocalDate.of(2027, 1, 1);
        assertEq(fallback, CountdownFormatter.parseDate("bad-date", fallback), "invalid parse fallback");
        assertEq(fallback, CountdownFormatter.parseDate("", fallback), "empty parse fallback");

        // 自适应尺寸模式与字号缩放测试
        WidgetSizeCalculator.Metrics tinySmall = WidgetSizeCalculator.calculate(40, 40, "12", "天");
        WidgetSizeCalculator.Metrics tinyNormal = WidgetSizeCalculator.calculate(70, 70, "12", "天");
        WidgetSizeCalculator.Metrics tinyWideShort = WidgetSizeCalculator.calculate(140, 46, "12", "天");
        WidgetSizeCalculator.Metrics regular = WidgetSizeCalculator.calculate(160, 72, "12", "天");
        WidgetSizeCalculator.Metrics large = WidgetSizeCalculator.calculate(180, 180, "12", "天");
        WidgetSizeCalculator.Metrics huge = WidgetSizeCalculator.calculate(280, 220, "12", "天");

        assertEq(WidgetSizeCalculator.Mode.TINY, tinySmall.mode, "40x40 should be TINY");
        assertEq(WidgetSizeCalculator.Mode.TINY, tinyNormal.mode, "70x70 should be TINY");
        assertEq(WidgetSizeCalculator.Mode.TINY, tinyWideShort.mode, "140x46 short bar should be TINY");
        assertEq(WidgetSizeCalculator.Mode.REGULAR, regular.mode, "160x72 should be REGULAR");
        assertEq(WidgetSizeCalculator.Mode.LARGE, large.mode, "180x180 should be LARGE");
        assertEq(WidgetSizeCalculator.Mode.LARGE, huge.mode, "280x220 should be LARGE");

        assertTrue(tinySmall.daysSp < tinyNormal.daysSp, "smaller widget should have smaller font");
        assertTrue(tinyNormal.daysSp < regular.daysSp, "regular widget should be larger than tiny");
        assertTrue(regular.daysSp < large.daysSp, "large widget should be larger than regular");
        assertTrue(large.daysSp < huge.daysSp, "huge widget should be larger than large");

        // 位数更多时字号自动收敛避免溢出
        WidgetSizeCalculator.Metrics tiny4Digits = WidgetSizeCalculator.calculate(64, 64, "1234", "天");
        assertTrue(tiny4Digits.daysSp < tinyNormal.daysSp, "4-digit tiny text should shrink");

        // 关闭“天”字单位后，同样尺寸下纯数字字号更大或至少不小于带单位时
        WidgetSizeCalculator.Metrics tinyNoUnit = WidgetSizeCalculator.calculate(64, 64, "12", "");
        WidgetSizeCalculator.Metrics tinyWithUnit = WidgetSizeCalculator.calculate(64, 64, "12", "天");
        assertTrue(tinyNoUnit.daysSp >= tinyWithUnit.daysSp, "hiding unit should give equal or larger font");

        // 用户自定义字号倍率缩放测试（60% < 100% < 160%）
        WidgetSizeCalculator.Metrics scaleSmall = WidgetSizeCalculator.calculate(160, 72, "12", "天", 70);
        WidgetSizeCalculator.Metrics scaleDefault = WidgetSizeCalculator.calculate(160, 72, "12", "天", 100);
        WidgetSizeCalculator.Metrics scaleLarge = WidgetSizeCalculator.calculate(160, 72, "12", "天", 150);
        assertTrue(scaleSmall.daysSp < scaleDefault.daysSp, "70% scale should be smaller than 100%");
        assertTrue(scaleDefault.daysSp < scaleLarge.daysSp, "150% scale should be larger than 100%");

        // 下一个闹钟时间格式化测试
        ZoneId sh = ZoneId.of("Asia/Shanghai");
        long now10 = LocalDateTime.of(2026, 12, 20, 10, 0, 0).atZone(sh).toInstant().toEpochMilli();

        AlarmFormatter.Result noAlarm = AlarmFormatter.format(now10, -1L, sh);
        assertEq(false, noAlarm.hasAlarm, "no alarm flag");
        assertEq("无", noAlarm.displayText, "no alarm text");

        long at12 = LocalDateTime.of(2026, 12, 20, 12, 0, 0).atZone(sh).toInstant().toEpochMilli();
        AlarmFormatter.Result twoHours = AlarmFormatter.format(now10, at12, sh);
        assertEq(true, twoHours.hasAlarm, "2h flag");
        assertEq("2小时", twoHours.displayText, "10:00 -> 12:00 should be 2小时");
        assertEq("今天 12:00", twoHours.timeLabel, "2h label");

        long at1130 = LocalDateTime.of(2026, 12, 20, 11, 30, 0).atZone(sh).toInstant().toEpochMilli();
        AlarmFormatter.Result oneAndHalf = AlarmFormatter.format(now10, at1130, sh);
        assertEq("1时30分", oneAndHalf.displayText, "10:00 -> 11:30 should be 1时30分");

        long at1045 = LocalDateTime.of(2026, 12, 20, 10, 45, 0).atZone(sh).toInstant().toEpochMilli();
        AlarmFormatter.Result fortyFive = AlarmFormatter.format(now10, at1045, sh);
        assertEq("45分钟", fortyFive.displayText, "10:00 -> 10:45 should be 45分钟");

        long tomorrow0730 = LocalDateTime.of(2026, 12, 21, 7, 30, 0).atZone(sh).toInstant().toEpochMilli();
        AlarmFormatter.Result nextDay = AlarmFormatter.format(now10, tomorrow0730, sh);
        assertEq("明天 07:30", nextDay.timeLabel, "tomorrow label");

        // 微信转发内容解析测试
        SharedItemParser.ParsedText wxArticle = SharedItemParser.parseText(
                "", "如何做好时间管理 https://mp.weixin.qq.com/s/abc123XYZ");
        assertEq(SharedItemParser.TYPE_WECHAT_ARTICLE, wxArticle.type, "wechat article type");
        assertEq("https://mp.weixin.qq.com/s/abc123XYZ", wxArticle.url, "wechat article url");
        assertEq("如何做好时间管理", wxArticle.title, "wechat article title");

        SharedItemParser.ParsedText wxVideo = SharedItemParser.parseText(
                "超赞视频号", "看看这个视频号 https://channels.weixin.qq.com/web/pages/feed?oid=1");
        assertEq(SharedItemParser.TYPE_WECHAT_VIDEO, wxVideo.type, "wechat video type");
        assertEq("超赞视频号", wxVideo.title, "wechat video subject title");

        SharedItemParser.ParsedText normalLink = SharedItemParser.parseText(
                "", "官网 https://example.com/a。");
        assertEq(SharedItemParser.TYPE_LINK, normalLink.type, "normal link type");
        assertEq("https://example.com/a", normalLink.url, "trim trailing chinese period");

        SharedItemParser.ParsedText plainText = SharedItemParser.parseText("", "明天记得带钥匙");
        assertEq(SharedItemParser.TYPE_TEXT, plainText.type, "plain text type");
        assertEq("", plainText.url, "plain text empty url");

        // 基于真实微信转发 zip 内的 聊天记录.txt 格式测试（仅保留公众号与视频号，跳过图片/视频）
        String realChatLog =
                "·[视频号] 本色出演#阿卡贝拉纯人声 #纯人声 #搞笑 https://weixin.qq.com/sph/A6EGyBRsJh\n"
                + "·[图片] 微信图片_202612201118_1.jpg\r\n"
                + "·[视频] 微信视频_202612201119_1.mp4\n"
                + "·[链接] 我嘞个天！花 331 积分、4 个小时，我和 AI 居然干出 3 集暗黑史诗 CG 过场动画！ "
                + "https://mp.weixin.qq.com/s?chksm=90714ea1&mid=2247609896&sn=9be858b6\n"
                + "·[链接] 普通网页 https://example.com/page\n";
        java.util.List<SharedItemParser.ParsedText> extracted = SharedItemParser.parseWeChatChatLog(realChatLog);
        assertEq(2, extracted.size(), "should only extract wechat video and article");
        assertEq(SharedItemParser.TYPE_WECHAT_VIDEO, extracted.get(0).type, "first item video");
        assertEq("本色出演#阿卡贝拉纯人声 #纯人声 #搞笑", extracted.get(0).title, "video title");
        assertEq("https://weixin.qq.com/sph/A6EGyBRsJh", extracted.get(0).url, "video url");
        assertEq(SharedItemParser.TYPE_WECHAT_ARTICLE, extracted.get(1).type, "second item article");
        assertEq("https://mp.weixin.qq.com/s?chksm=90714ea1&mid=2247609896&sn=9be858b6", extracted.get(1).url, "article url");

        // 只有图片的 zip 应返回空列表
        String imageOnlyLog = "·[图片] 微信图片_202612201118_1.jpg\n";
        assertEq(0, SharedItemParser.parseWeChatChatLog(imageOnlyLog).size(), "image only zip should skip");

        // 跨行微信聊天记录（标题在上一行、URL 在下一行）+ 图片/视频混排忽略测试
        String multiLineChatLog =
                "·[链接] 跨行标题测试文章\n"
                + "https://mp.weixin.qq.com/s?mid=1001\n"
                + "·[图片] 微信图片_1.jpg\n"
                + "·[视频号] 跨行视频号片段\n"
                + "https://weixin.qq.com/sph/TEST123\n"
                + "·[视频] 微信视频_1.mp4\n";
        java.util.List<SharedItemParser.ParsedText> multiExtracted =
                SharedItemParser.parseWeChatChatLog(multiLineChatLog);
        assertEq(2, multiExtracted.size(), "multiline chatlog should extract 2 links");
        assertEq(SharedItemParser.TYPE_WECHAT_ARTICLE, multiExtracted.get(0).type, "multiline article type");
        assertEq("跨行标题测试文章", multiExtracted.get(0).title, "multiline article title");
        assertEq("https://mp.weixin.qq.com/s?mid=1001", multiExtracted.get(0).url, "multiline article url");
        assertEq(SharedItemParser.TYPE_WECHAT_VIDEO, multiExtracted.get(1).type, "multiline video type");
        assertEq("跨行视频号片段", multiExtracted.get(1).title, "multiline video title");

        // decodeTextBytes UTF-8 与 GBK 解码测试
        String sampleCn = "·[链接] 中文测试 https://mp.weixin.qq.com/s/cn1";
        byte[] utf8Bytes = sampleCn.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] gbkBytes = sampleCn.getBytes(java.nio.charset.Charset.forName("GBK"));
        assertEq(sampleCn, SharedItemParser.decodeTextBytes(utf8Bytes), "decode utf8");
        assertEq(sampleCn, SharedItemParser.decodeTextBytes(gbkBytes), "decode gbk");

        // 微信 http:// 链接自动规范化为 https:// 测试
        assertEq("https://mp.weixin.qq.com/s?mid=123",
                SharedItemParser.extractFirstUrl("文章 http://mp.weixin.qq.com/s?mid=123"),
                "normalize mp http to https");
        assertEq("https://weixin.qq.com/sph/ABC",
                SharedItemParser.extractFirstUrl("视频 http://weixin.qq.com/sph/ABC"),
                "normalize sph http to https");

        // 标题残留 http:// URL 清理测试
        SharedItemParser.ParsedText cleanTitle = SharedItemParser.parseText(
                "", "5443元:史上最强\"马尔代夫\"穷游攻略 http://mp.weixin.qq.com/s?__biz=abc&mid=1");
        assertEq("5443元:史上最强\"马尔代夫\"穷游攻略", cleanTitle.title, "title should strip raw http url");
        assertEq("https://mp.weixin.qq.com/s?__biz=abc&mid=1", cleanTitle.url, "url should be https");
        assertTrue(!cleanTitle.title.contains("http"), "title must not contain http");

        // NotifyHub 转发配置规范化、地址推导与标签解析测试
        assertEq("https://msg.kapen.com/hook/wechat",
                NotifyHubConfig.normalizeHookUrl("https://msg.kapen.com"),
                "normalize bare domain adds /hook/wechat");
        assertEq("https://msg.kapen.com/hook/wechat",
                NotifyHubConfig.normalizeHookUrl("https://msg.kapen.com/"),
                "normalize trailing slash adds /hook/wechat");
        assertEq("https://msg.kapen.com/hook/custom",
                NotifyHubConfig.normalizeHookUrl("https://msg.kapen.com/hook/custom/"),
                "preserve custom hook path");
        assertEq("https://msg.kapen.com/health",
                NotifyHubConfig.buildHealthUrl("https://msg.kapen.com/hook/wechat"),
                "derive health url");
        assertEq("https://msg.kapen.com/memos",
                NotifyHubConfig.buildMemosPageUrl("https://msg.kapen.com/hook/wechat"),
                "derive memos page url");
        assertEq("http://192.168.1.10:1001/health",
                NotifyHubConfig.buildHealthUrl("http://192.168.1.10:1001/hook/wechat"),
                "derive health url with port");
        java.util.List<String> nhTags = NotifyHubConfig.parseTags("#微信收藏, 重要，#微信收藏  #阅读");
        assertEq(3, nhTags.size(), "parseTags deduplicates and strips #");
        assertEq("微信收藏", nhTags.get(0), "first tag");
        assertEq("重要", nhTags.get(1), "second tag");
        assertEq("阅读", nhTags.get(2), "third tag");
        assertEq("https://msg.kapen.com/hook/wechat/result/msg_123",
                NotifyHubConfig.buildHookResultUrl("https://msg.kapen.com/hook/wechat", "msg_123"),
                "derive hook result url");
        assertEq("https://msg.kapen.com/hook/wechat/result/msg_123?token=tok1",
                NotifyHubConfig.buildHookResultUrl("https://msg.kapen.com/hook/wechat/tok1", "msg_123"),
                "derive hook result url with path token");
        assertEq("https://msg.kapen.com/api/v1/messages/msg_123/result",
                NotifyHubConfig.buildHookResultUrl("https://msg.kapen.com/api/v1/messages", "msg_123"),
                "derive api v1 result url");
        assertEq("https://msg.kapen.com/media/v/memo_1/sig/video.mp4",
                NotifyHubConfig.resolveAbsoluteUrl("https://msg.kapen.com/hook/wechat", "/media/v/memo_1/sig/video.mp4"),
                "resolve relative signed media url");
        assertEq("https://cdn.example.com/v.mp4",
                NotifyHubConfig.resolveAbsoluteUrl("https://msg.kapen.com/hook/wechat", "https://cdn.example.com/v.mp4"),
                "keep absolute video url");
        assertEq("http://192.168.1.10:1001/media/v/m1/s1/video.mp4",
                NotifyHubConfig.resolveAbsoluteUrl("http://192.168.1.10:1001/hook/wechat", "/media/v/m1/s1/video.mp4"),
                "resolve relative media url with port");
        assertEq("https://msg.kapen.com/memos?token=demo_tok_123",
                NotifyHubConfig.resolveMemosPageUrl("https://msg.kapen.com/memos?token=demo_tok_123", "https://msg.kapen.com/hook/wechat"),
                "resolve full custom memos url");
        assertEq("https://msg.kapen.com/memos?token=demo_tok_123",
                NotifyHubConfig.resolveMemosPageUrl("/memos?token=demo_tok_123", "https://msg.kapen.com/hook/wechat"),
                "resolve relative custom memos url");
        assertEq("https://msg.kapen.com/memos?token=demo_tok_123",
                NotifyHubConfig.resolveMemosPageUrl("demo_tok_123", "https://msg.kapen.com/hook/wechat"),
                "resolve memos token shorthand");
        assertEq(NotifyHubConfig.DEFAULT_MEMOS_PAGE_URL,
                NotifyHubConfig.resolveMemosPageUrl("", "https://msg.kapen.com/hook/wechat"),
                "resolve empty custom memos url fallback");
        assertEq("http://192.168.1.10:1001/memos",
                NotifyHubConfig.resolveMemosPageUrl("", "http://192.168.1.10:1001/hook/wechat"),
                "resolve empty custom memos url for custom origin");

        // 时钟天气格式化与刷新冷却判断测试
        assertEq("晴", WeatherFormatter.describeWmoCode(0), "wmo 0 clear");
        assertEq("雷阵雨", WeatherFormatter.describeWmoCode(95), "wmo 95 thunderstorm");
        assertEq("☀", WeatherFormatter.iconForWmoCode(0, true), "clear day icon");
        assertEq("🌙", WeatherFormatter.iconForWmoCode(0, false), "clear night icon");
        assertEq("☀ 晴 18°", WeatherFormatter.formatWeatherSummary(17.6, 0, true), "summary format");
        assertEq("点击刷新天气", WeatherFormatter.formatWeatherSummary(Double.NaN, -1, true), "unknown summary");
        assertEq("深圳 · 12°/21°", WeatherFormatter.formatWeatherDetail("深圳", 12.2, 20.8, true), "detail with range");
        assertEq("深圳", WeatherFormatter.formatWeatherDetail("深圳", 12.2, 20.8, false), "detail city only");
        assertEq("12°/21°", WeatherFormatter.formatHighLowOrCity("深圳", 12.2, 20.8, true), "high low range only");
        assertEq("深圳", WeatherFormatter.formatHighLowOrCity("深圳", Double.NaN, Double.NaN, true), "high low fallback city");

        long t0 = 1_700_000_000_000L;
        WeatherConfig freshCfg = new WeatherConfig(1, "深圳", 22.54, 114.05, 3, 50, 4, 100, 0, 30, true,
                18.0, 0, true, 12.0, 21.0, t0);
        assertEq(false, freshCfg.isStale(t0 + 10 * 60_000L), "10 min should not be stale");
        assertEq(true, freshCfg.isStale(t0 + 31 * 60_000L), "31 min should be stale");

        // 亮屏刷新环形日志缓冲区测试
        assertEq("", AlarmFormatter.appendLogLine("", "   ", 8), "blank log line ignored");
        String log1 = AlarmFormatter.appendLogLine("", "10:00:01 [A] one", 3);
        assertEq("10:00:01 [A] one", log1, "append first log line");
        String log2 = AlarmFormatter.appendLogLine(log1, "10:00:02 [B] two", 3);
        String log3 = AlarmFormatter.appendLogLine(log2, "10:00:03 [C] three", 3);
        String log4 = AlarmFormatter.appendLogLine(log3, "10:00:04 [D] four", 3);
        assertEq("10:00:02 [B] two\n10:00:03 [C] three\n10:00:04 [D] four", log4, "ring buffer keeps latest 3 lines");

        // 吉利星愿格式化与阿里云网关签名测试
        assertEq("420", GeelyFormatter.formatRangeNumber(420), "range format");
        assertEq("--", GeelyFormatter.formatRangeNumber(-1), "unknown range format");
        assertEq("82%", GeelyFormatter.formatSubLine(82, 0), "not charging hides remaining time");
        assertEq("82%", GeelyFormatter.formatSubLine(82, -1), "negative minutes hides remaining time");
        assertEq("82% ⚡ 45分", GeelyFormatter.formatSubLine(82, 45), "charging shows bolt and minutes");
        assertEq("60% ⚡ 1小时15分", GeelyFormatter.formatSubLine(60, 75), "charging shows hours and minutes");
        assertEq("95% ⚡ 2小时", GeelyFormatter.formatSubLine(95, 120), "charging shows exact hours");
        assertEq("--%", GeelyFormatter.formatSubLine(-1, 0), "unknown soc format");
        assertEq(
                "/api/v1/login/mobileCodeLogin?appVersion=1.46.0&mobile=13800138000",
                GeelyFormatter.sortQueryParams("/api/v1/login/mobileCodeLogin?mobile=13800138000&appVersion=1.46.0"),
                "sort query params"
        );
        assertEq("mZFLkyvTelC5g8XnyQrpOw==", GeelyFormatter.calculateContentMd5("{}"), "empty json md5");
        assertEq("1B2M2Y8AsgTpgAmY7PhCfg==", GeelyFormatter.calculateContentMd5(""), "empty body md5");
        String sig = GeelyFormatter.calculateSignature(
                "POST",
                "application/json; charset=utf-8",
                GeelyFormatter.calculateContentMd5("{}"),
                "application/json; charset=utf-8",
                "Thu, 01 Jan 2026 00:00:00 GMT",
                "usp-gateway-code",
                "204373120",
                "nonce-1",
                "1767225600000",
                "/vc/app/v1/vehicle/control/myList",
                "XfH7OiOe07vorWwvGQdCqh6quYda9yGW"
        );
        assertTrue(sig != null && sig.length() == 44 && sig.endsWith("="), "hmac sha256 base64 signature shape");
        assertEq(32, GeelyFormatter.md5Hex("test-device-sn").length(), "md5 hex length");
        assertEq("Thu, 01 Jan 2026 08:00:00 GMT+8",
                GeelyFormatter.formatIosDateGmt8(1767225600000L),
                "ios date gmt+8");
        assertEq("eFEWNEBp2JLojiWD/SCkH0BBCrDpNqNCQs46b0V1rYk=",
                GeelyFormatter.calculateIosGalaxySignature(
                        "POST",
                        "application/json",
                        "",
                        "application/json; charset=UTF-8",
                        "Thu, 01 Jan 2026 08:00:00 GMT+8",
                        "204925390",
                        "NONCE-1",
                        "1767225600000",
                        "",
                        "",
                        "/api/v1/login/mobileCodeLogin?verificationCode=123456&mobile=13800138000",
                        "bVy52qsT6U5ElPOZN4vTkhnMdzedMjx6"
                ),
                "ios galaxy signature empty token");
        assertEq("d37uiFaG5JxKWXOJrurkh+JgTM/kHjiCrtQOs1VOSEo=",
                GeelyFormatter.calculateIosGalaxySignature(
                        "GET",
                        "application/json",
                        "1B2M2Y8AsgTpgAmY7PhCfg==",
                        "application/json; charset=UTF-8",
                        "Thu, 01 Jan 2026 08:00:00 GMT+8",
                        "204925390",
                        "NONCE-2",
                        "1767225600000",
                        "10086",
                        "tok_abc",
                        "/api/v1/oauth2/code?scope=a,b&client_id=1",
                        "bVy52qsT6U5ElPOZN4vTkhnMdzedMjx6"
                ),
                "ios galaxy signature with token");
        assertEq(0, GeelyFormatter.sanitizeMinutesToFull(-1), "sanitize negative minutes");
        assertEq(0, GeelyFormatter.sanitizeMinutesToFull(0), "sanitize zero minutes");
        assertEq(45, GeelyFormatter.sanitizeMinutesToFull(45), "sanitize valid minutes");
        assertEq(0, GeelyFormatter.sanitizeMinutesToFull(2047), "sanitize sentinel 2047");
        assertEq(0, GeelyFormatter.sanitizeMinutesToFull(65535), "sanitize sentinel 65535");
        assertEq("nuufMLxP5oE4O06AMn4DoIWbqok=",
                GeelyFormatter.calculateXchangerSignature(
                        "POST",
                        "/auth/account/session/secure?identity_type=geelygalaxy",
                        "1767225600000",
                        "abc-123456789012ABCDEFG1767225600000",
                        "{\"authCode\":\"code123\"}",
                        "8c5d1f3a09e6b427d0c23a8f59b47e21"
                ),
                "xchanger post signature");
        assertEq("fgzzIwFYVDAJGl2A0szJMtwGvuA=",
                GeelyFormatter.calculateXchangerSignature(
                        "GET",
                        "/remote-control/vehicle/status/TESTVIN0000000001?userId=42&latest=&target=",
                        "1767225600000",
                        "def-123456789012HIJKLMN1767225600000",
                        "",
                        "8c5d1f3a09e6b427d0c23a8f59b47e21"
                ),
                "xchanger get signature");
        assertEq(true, GeelyFormatter.isAuthFailure("user-login-invalid-expired", ""), "auth expired code");
        assertEq(true, GeelyFormatter.isAuthFailure("A00004", ""), "auth A00004 code");
        assertEq(false, GeelyFormatter.isAuthFailure("B00000", "服务器出了点小差"), "B00000 not auth error");
        long nowMs = 1_798_438_000_000L;
        assertEq(nowMs + 25L * 60_000L, GeelyFormatter.normalizeExpireAtMillis(0L, nowMs), "expire fallback 25m");
        assertEq(nowMs + 1_799_000L, GeelyFormatter.normalizeExpireAtMillis(1799L, nowMs), "expire relative sec");
        assertEq(1_798_440_000_000L, GeelyFormatter.normalizeExpireAtMillis(1_798_440_000L, nowMs), "expire epoch sec");
        assertEq(1_798_440_000_000L, GeelyFormatter.normalizeExpireAtMillis(1_798_440_000_000L, nowMs), "expire epoch ms");

        // 熄火未锁车/未关窗状态机与 5 分钟阈值测试
        assertEq(true, GeelyFormatter.isEngineOffParked("engine_off", 0.0, "3"), "engine_off parked");
        assertEq(false, GeelyFormatter.isEngineOffParked("engine_running", 0.0, "3"), "engine_running not parked");
        assertEq(false, GeelyFormatter.isEngineOffParked("engine_off", 12.0, "3"), "moving not parked");
        assertEq(true, GeelyFormatter.isEngineOffParked("", 0.0, "3"), "park brake fallback parked");
        assertEq(false, GeelyFormatter.isEngineOffParked("", Double.NaN, ""), "unknown not parked");

        assertEq(true, GeelyFormatter.isXchangerUnlocked("0", "1"), "central 0 unlocked");
        assertEq(true, GeelyFormatter.isXchangerUnlocked("1", "0"), "driver lock 0 unlocked");
        assertEq(false, GeelyFormatter.isXchangerUnlocked("1", "1"), "both 1 locked");
        assertEq(false, GeelyFormatter.isXchangerUnlocked("2", "2"), "both 2 double locked");
        assertEq(false, GeelyFormatter.isXchangerUnlocked("", ""), "empty lock safe false");

        assertEq(false, GeelyFormatter.isXchangerUnclosed(
                new String[]{"2", "2", "2", "2"}, new int[]{0, 0, 0, 0}, "0", "0"), "all closed");
        assertEq(true, GeelyFormatter.isXchangerUnclosed(
                new String[]{"2", "1", "2", "2"}, new int[]{0, 0, 0, 0}, "0", "0"), "one window open");
        assertEq(true, GeelyFormatter.isXchangerUnclosed(
                new String[]{"2", "2", "2", "2"}, new int[]{0, 0, 15, 0}, "0", "0"), "window pos > 0");
        assertEq(true, GeelyFormatter.isXchangerUnclosed(
                new String[]{"2", "2", "2", "2"}, new int[]{0, 0, 0, 0}, "1", "0"), "trunk open");
        assertEq(true, GeelyFormatter.isXchangerUnclosed(
                new String[]{"2", "2", "2", "2"}, new int[]{0, 0, 0, 0}, "0", "1"), "hood open");

        long s0 = GeelyFormatter.updateAlertSince(true, 0L, 1_000_000L);
        assertEq(1_000_000L, s0, "alert starts");
        assertEq(1_000_000L, GeelyFormatter.updateAlertSince(true, s0, 1_100_000L), "alert keeps start");
        assertEq(false, GeelyFormatter.isAlertTriggered(s0, 1_000_000L + 299_000L, GeelyFormatter.ALERT_DURATION_MS), "under 5 min no alert");
        assertEq(true, GeelyFormatter.isAlertTriggered(s0, 1_000_000L + 300_000L, GeelyFormatter.ALERT_DURATION_MS), "at 5 min alert");
        assertEq(0L, GeelyFormatter.updateAlertSince(false, s0, 1_400_000L), "alert clears");
        assertEq("未锁车 未关窗", GeelyFormatter.formatAlertTag(true, true), "both alert tag");
        assertEq("未锁车", GeelyFormatter.formatAlertTag(true, false), "unlock alert tag");
        assertEq("未关窗", GeelyFormatter.formatAlertTag(false, true), "unclosed alert tag");
        assertEq("", GeelyFormatter.formatAlertTag(false, false), "no alert tag");

        // 纯电车静止停放识别（兼容未锁车维持上电/便利电）
        assertEq(true, GeelyFormatter.isStationaryParked("engine_running", "1", 0.0, "", false), "ev running speed 0 um 1 parked");
        assertEq(false, GeelyFormatter.isStationaryParked("engine_off", "13", 0.0, "1", false), "um 13 driving not parked");
        assertEq(false, GeelyFormatter.isStationaryParked("engine_off", "0", 12.0, "1", false), "speed > 1 not parked");
        assertEq(true, GeelyFormatter.isStationaryParked("engine_running", "", Double.NaN, "", true), "charging parked");
        assertEq(true, GeelyFormatter.isStationaryParked("", "", Double.NaN, "1", false), "park brake 1 parked");
        assertEq(true, GeelyFormatter.isStationaryParked("", "0", Double.NaN, "", false), "um 0 parked");
        assertEq(false, GeelyFormatter.isStationaryParked("", "", Double.NaN, "", false), "all unknown not parked");
        assertEq(true, GeelyFormatter.isStationaryParked("engine_running", "", 0.0, "", false), "ev speed 0 parked");

        // 车载蓝牙离车时间借用与防误报状态机测试
        long tBase = 2_000_000_000L;
        long left10mAgo = tBase - 10L * 60_000L;
        long borrowed = GeelyFormatter.resolveAlertSince(true, 0L, left10mAgo, tBase - 20L * 60_000L, tBase);
        assertEq(left10mAgo, borrowed, "borrow recent leftCarAt");
        assertEq(true, GeelyFormatter.isAlertTriggered(borrowed, tBase, GeelyFormatter.ALERT_DURATION_MS), "borrowed 10m triggers alert immediately");
        assertEq(tBase, GeelyFormatter.resolveAlertSince(true, 0L, left10mAgo, tBase - 5L * 60_000L, tBase), "normal after leftCarAt ignores old disconnect");
        assertEq(tBase, GeelyFormatter.resolveAlertSince(true, 0L, tBase - 25L * 3600_000L, 0L, tBase), "stale leftCarAt over 24h ignored");
        assertEq(0L, GeelyFormatter.resolveAlertSince(false, borrowed, left10mAgo, 0L, tBase), "in car or normal resets to 0");
        assertEq(borrowed, GeelyFormatter.resolveAlertSince(true, borrowed, tBase - 1_000L, 0L, tBase), "keep existing alert start");

        // 电量百分比语义色阶边界测试
        assertEq(GeelyFormatter.COLOR_BATTERY_UNKNOWN, GeelyFormatter.getBatteryColor(-1), "battery unknown gray");
        assertEq(GeelyFormatter.COLOR_BATTERY_LOW, GeelyFormatter.getBatteryColor(0), "battery 0 red");
        assertEq(GeelyFormatter.COLOR_BATTERY_LOW, GeelyFormatter.getBatteryColor(20), "battery 20 red");
        assertEq(GeelyFormatter.COLOR_BATTERY_MID, GeelyFormatter.getBatteryColor(21), "battery 21 orange");
        assertEq(GeelyFormatter.COLOR_BATTERY_MID, GeelyFormatter.getBatteryColor(40), "battery 40 orange");
        assertEq(GeelyFormatter.COLOR_BATTERY_HIGH, GeelyFormatter.getBatteryColor(41), "battery 41 green");
        assertEq(GeelyFormatter.COLOR_BATTERY_HIGH, GeelyFormatter.getBatteryColor(82), "battery 82 green");
        assertEq(GeelyFormatter.COLOR_BATTERY_HIGH, GeelyFormatter.getBatteryColor(100), "battery 100 green");

        // XCHANGER 车窗细粒度判断与远程控车请求体构造测试
        assertEq(false, GeelyFormatter.isXchangerWindowOpen(
                new String[]{"2", "2", "2", "2"}, new int[]{0, 0, 0, 0}), "windows all closed");
        assertEq(true, GeelyFormatter.isXchangerWindowOpen(
                new String[]{"2", "1", "2", "2"}, new int[]{0, 0, 0, 0}), "window status open");
        assertEq(true, GeelyFormatter.isXchangerWindowOpen(
                new String[]{"2", "2", "2", "2"}, new int[]{0, 0, 12, 0}), "window pos open");

        String lockBody = GeelyFormatter.buildXchangerCommandBody(
                "RDL_2", "start", "door", "all", "u123", 1_700_000_000_000L);
        assertTrue(lockBody.contains("\"serviceId\":\"RDL_2\""), "lock serviceId");
        assertTrue(lockBody.contains("\"command\":\"start\""), "lock command");
        assertTrue(lockBody.contains("{\"key\":\"door\",\"value\":\"all\"}"), "lock param");
        assertTrue(lockBody.contains("\"timestamp\":\"1700000000000\""), "lock timestamp");
        assertTrue(lockBody.contains("\"userId\":\"u123\""), "lock userId");

        String closeWinBody = GeelyFormatter.buildXchangerCommandBody(
                "RWS_2", "stop", "target", "window", "u123", 1_700_000_000_000L);
        assertTrue(closeWinBody.contains("\"serviceId\":\"RWS_2\""), "close window serviceId");
        assertTrue(closeWinBody.contains("\"command\":\"stop\""), "close window command");
        assertTrue(closeWinBody.contains("{\"key\":\"target\",\"value\":\"window\"}"), "close window param");

        String closeTrunkBody = GeelyFormatter.buildXchangerCommandBody(
                "RDL_2", "start", "target", "trunk", "u123", 1_700_000_000_000L);
        assertTrue(closeTrunkBody.contains("\"serviceId\":\"RDL_2\""), "close trunk serviceId");
        assertTrue(closeTrunkBody.contains("{\"key\":\"target\",\"value\":\"trunk\"}"), "close trunk param");

        // WebDAV 目标路径规范化测试（默认 123云盘端点）
        assertEq("https://webdav.123pan.cn/webdav/1countdown-backup.enc",
                WebDavConfig.normalizeTargetUrl(WebDavConfig.DEFAULT_BASE_URL), "webdav default url");
        assertEq("https://webdav.123pan.cn/webdav/1countdown-backup.enc",
                WebDavConfig.normalizeTargetUrl("https://webdav.123pan.cn/webdav/"), "webdav trailing slash");
        assertEq("https://webdav.123pan.cn/webdav/custom/my.enc",
                WebDavConfig.normalizeTargetUrl("https://webdav.123pan.cn/webdav/custom/my.enc"), "webdav custom filename");
        assertEq("", WebDavConfig.normalizeTargetUrl("   "), "webdav empty url");
        assertEq("https://webdav.123pan.cn/webdav/",
                WebDavConfig.buildParentDirUrl("https://webdav.123pan.cn/webdav/1countdown-backup.enc"), "webdav parent dir");

        // 端到端备份加密往返、随机盐与篡改检测测试（仅使用虚构测试口令）
        String samplePlain = "{\"refreshToken\":\"rt_demo_123\",\"vehicleName\":\"吉利星愿\"}";
        String enc1 = BackupCrypto.encrypt(samplePlain, "test-pass-123");
        String enc2 = BackupCrypto.encrypt(samplePlain, "test-pass-123");
        assertTrue(!enc1.contains("rt_demo_123"), "cipher hides plaintext");
        assertTrue(!enc1.equals(enc2), "random salt and iv produce distinct cipher");
        assertEq(samplePlain, BackupCrypto.decrypt(enc1, "test-pass-123"), "decrypt roundtrip");
        boolean wrongPassFailed = false;
        try {
            BackupCrypto.decrypt(enc1, "wrong-pass");
        } catch (IllegalArgumentException expected) {
            wrongPassFailed = true;
        }
        assertTrue(wrongPassFailed, "wrong passphrase rejected");
        boolean tamperFailed = false;
        try {
            BackupCrypto.decrypt(enc1.replace("\"v\":1", "\"v\":1").replace("A", "B"), "test-pass-123");
        } catch (Exception expected) {
            tamperFailed = true;
        }
        assertTrue(tamperFailed, "tampered ciphertext rejected");

        // 九宫格对齐方式边界钳制测试
        com.oneplus.countdownwidget.WidgetConfig alignClamped =
                new com.oneplus.countdownwidget.WidgetConfig(99, "t", "2027-01-01", 0, 50, 0, true, 100, 0, 99);
        assertEq(com.oneplus.countdownwidget.WidgetConfig.ALIGN_BOTTOM_RIGHT, alignClamped.textAlign, "align clamp high");
        com.oneplus.countdownwidget.WidgetConfig alignLow =
                new com.oneplus.countdownwidget.WidgetConfig(99, "t", "2027-01-01", 0, 50, 0, true, 100, 0, -5);
        assertEq(com.oneplus.countdownwidget.WidgetConfig.ALIGN_TOP_LEFT, alignLow.textAlign, "align clamp low");

        // 应用内更新语义化版本比较测试
        assertEq(true, VersionChecker.isNewerVersion("v1.11.0", "1.10.0"), "minor version newer");
        assertEq(true, VersionChecker.isNewerVersion("v2.0.0", "1.99.99"), "major version newer");
        assertEq(false, VersionChecker.isNewerVersion("v1.10.0", "1.10.0"), "same version not newer");
        assertEq(false, VersionChecker.isNewerVersion("v1.9.6", "1.10.0"), "older version not newer");
        assertEq(true, VersionChecker.isNewerVersion("1.10.1", "1.10"), "patch version newer");
        assertEq(false, VersionChecker.isNewerVersion("invalid", "1.10.0"), "invalid remote tag");

        System.out.println("ALL TESTS PASSED (" + passed + " assertions)");
    }

    private static void assertTrue(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError(name + ": expected true");
        }
        passed++;
    }

    private static void assertEq(Object expected, Object actual, String name) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(name + ": expected=" + expected + ", actual=" + actual);
        }
        passed++;
    }
}
