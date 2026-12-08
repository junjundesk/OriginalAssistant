package fun.qianxiao.originalassistant.appquery;

import org.junit.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;

import fun.qianxiao.originalassistant.bean.AppQueryResult;

import static org.junit.Assert.*;

public class StorePageTest {
    private AppQueryResult parse(StorePage page, String html) throws IOException {
        AppQueryResult result = new AppQueryResult();
        result.setPackageName("com.test");
        page.parse(html, result);
        return result;
    }

    @Test public void routesUsePackageNotAppLabel() {
        assertEquals("https://apkpure.com/cn/standoff-2-app/com.test", StorePage.APKPURE.detailUrl("com.test"));
        assertEquals("https://apkcombo.com/zh/angry-birds-2/com.test/", StorePage.APKCOMBO.detailUrl("com.test"));
        assertThrows(IllegalArgumentException.class, () -> StorePage.APKPURE.detailUrl("com.test/abc"));
    }

    @Test public void purePrefersFullImagesAndPreservesParagraphs() throws IOException {
        AppQueryResult result = parse(StorePage.APKPURE,
                "<link rel='canonical' href='/cn/correct-title/com.test'>"
                + "<div class='description'><p>第一段 &amp; 第二句</p><p>再玩一次<br>官网：https://test.com</p></div>"
                + "<img src='/advert.jpg'><div class='screenshots-list'>"
                + "<a class='screenshots-item' href='//cdn.test/full.jpg?a=1&amp;b=2'><img src='/thumb.jpg'></a>"
                + "<img data-original='//cdn.test/full.jpg?a=1&amp;b=2'><img src='data:,placeholder'></div>");
        assertEquals("第一段 & 第二句\n再玩一次", result.getAppIntroduction());
        assertEquals(Collections.singletonList("https://cdn.test/full.jpg?a=1&b=2"), result.getAppPictures());
    }

    @Test public void comboReadsDetailBodyAndLazyScreenshots() throws IOException {
        AppQueryResult result = parse(StorePage.APKCOMBO,
                "<link rel='canonical' href='/zh/actual-name/com.test/'>"
                + "<div class='description'><h2>说明</h2><div class='content'>保卫小鸟<br>多人游戏</div></div>"
                + "<div class='screenshots'><img data-src='shot.jpg' src='data:,placeholder'><img src='/2.jpg'></div>");
        assertEquals("保卫小鸟\n多人游戏", result.getAppIntroduction());
        assertEquals(Arrays.asList("https://apkcombo.com/zh/actual-name/com.test/shot.jpg", "https://apkcombo.com/2.jpg"), result.getAppPictures());
    }

    @Test public void comboUsesArticleRatherThanDownloadSummary() throws IOException {
        AppQueryResult result = parse(StorePage.APKCOMBO,
                "<link rel='canonical' href='/zh/actual-name/com.test/'><meta name='description' content='下载最新版本'>"
                + "<section id='sp-description'><h2>应用介绍</h2><div id='ak-about-body' class='entry-content'>"
                + "<p>游戏正文</p><h2>玩法</h2><p>弹射小鸟</p></div><button>展开更多</button></section>"
                + "<div id='nu-screenshots' class='screenshots'><a class='screenshot' href='/full.webp'><img src='/thumb.webp'></a></div>");
        assertEquals("游戏正文\n玩法\n弹射小鸟", result.getAppIntroduction());
        assertEquals(Collections.singletonList("https://apkcombo.com/full.webp"), result.getAppPictures());
    }

    @Test public void googlePlayFallbackGetsScreenshotsInsteadOfCoverOrRecommendedAppIcons() {
        assertEquals(Arrays.asList("https://cdn.test/one", "https://cdn.test/two"), GooglePlayAppQuerier.extractScreenshots(
                "<meta property='og:image' content='https://cdn.test/cover'><img alt='图标图片' src='https://cdn.test/icon'>"
                        + "<img alt='第 1 张屏幕截图，共 15 张' src='https://cdn.test/one'>"
                        + "<img alt='Screenshot 2 of 15' src='https://cdn.test/two'>"
                        + "<div data-screenshot-index='2'><img src='https://cdn.test/one'></div>"));
    }

    @Test public void comboSearchRecoversOnlyExactStoreDetailLinks() {
        String unrelated = "<a href='https://other.test/zh/game/com.test/'>game</a>"
                + "<a href='/zh/game/com.test.mod/'>game</a><a href='/zh/search/com.test/'>search</a>"
                + "<a href='/zh/game/com.test/download/apk'>download</a>";
        assertNull(StorePage.comboSearchMatch(unrelated, "com.test"));
        assertEquals("https://apkcombo.com/zh/actual-title/com.test/", StorePage.comboSearchMatch(unrelated
                + "<a href='/zh/actual-title/com.test/?source=search'>game</a>", "com.test"));
    }

    @Test public void rejectsChallengeAndDifferentPackage() {
        assertThrows(IOException.class, () -> parse(StorePage.APKCOMBO, "<meta name='description' content='请验证'><h1>请验证</h1>"));
        assertThrows(IOException.class, () -> parse(StorePage.APKPURE, "<link rel='canonical' href='/cn/app/com.other'><div class='description'>其他游戏</div>"));
    }

    @Test public void canUseVerifiedSummaryWithoutInventingScreenshots() throws IOException {
        AppQueryResult result = parse(StorePage.APKCOMBO, "<meta property='og:url' content='/zh/app/com.test/'>"
                + "<meta name='description' content='游戏摘要'><meta property='og:image' content='/logo.jpg'>");
        assertEquals("游戏摘要", result.getAppIntroduction());
        assertTrue(result.getAppPictures().isEmpty());
    }
}
