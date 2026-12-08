package fun.qianxiao.originalassistant.appquery;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

import fun.qianxiao.originalassistant.bean.AppQueryResult;

/** Detail-page markup and package-name routes for the two APK stores. */
public enum StorePage {
    APKPURE("https://apkpure.com/cn/standoff-2-app/", "", ".description, #describe .content",
            ".screenshots-list img, .screenshots img, img.lazy_screen"),
    APKCOMBO("https://apkcombo.com/zh/angry-birds-2/", "/", "#sp-description #ak-about-body, #description .description, .description .content, .description, [itemprop=description]",
            ".screenshots img, #screenshots img, .screenshot img, img[itemprop=screenshot]");

    private final String prefix, suffix, descriptionSelector, screenshotsSelector;

    StorePage(String prefix, String suffix, String descriptionSelector, String screenshotsSelector) {
        this.prefix = prefix;
        this.suffix = suffix;
        this.descriptionSelector = descriptionSelector;
        this.screenshotsSelector = screenshotsSelector;
    }

    String detailUrl(String packageName) {
        if (packageName == null || !packageName.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")) {
            throw new IllegalArgumentException("无效的应用包名");
        }
        return prefix + packageName + suffix;
    }

    static String comboSearchUrl(String pkg) {
        return "https://apkcombo.com/zh/search/" + pkg;
    }

    /** Only follow store detail routes for the exact package, never a similar name or a download link. */
    static String comboSearchMatch(String html, String pkg) {
        Document search = Jsoup.parse(html, comboSearchUrl(pkg));
        for (Element link : search.select("a[href]")) {
            try {
                URI uri = URI.create(link.absUrl("href"));
                if (!"https".equals(uri.getScheme()) || !"apkcombo.com".equalsIgnoreCase(uri.getRawAuthority())) continue;
                String path = uri.getRawPath();
                if (path.matches("/(?:zh/)?(?!search/)[A-Za-z0-9_%.-]+/" + java.util.regex.Pattern.quote(pkg) + "/?")) {
                    return "https://apkcombo.com" + path;
                }
            } catch (IllegalArgumentException ignored) {
                // Unrelated or malformed links do not invalidate the search page.
            }
        }
        return null;
    }

    void parse(String html, AppQueryResult result) throws IOException {
        String pkg = result.getPackageName();
        Document doc = Jsoup.parse(html, detailUrl(pkg));
        Element canonical = doc.selectFirst("link[rel=canonical][href], meta[property=og:url][content]");
        if (canonical != null) {
            String url = canonical.absUrl(canonical.hasAttr("href") ? "href" : "content");
            try {
                URI uri = URI.create(url);
                if (!URI.create(prefix).getHost().equalsIgnoreCase(uri.getHost()) ||
                        !uri.getPath().replaceFirst("/+$", "").endsWith("/" + pkg)) {
                    throw new IOException("详情页与包名不匹配");
                }
                doc.setBaseUri(url);
            } catch (IllegalArgumentException e) {
                throw new IOException("无效的详情页地址", e);
            }
        }

        String description = "";
        // Prefer the inner article over its wrapper (which can also contain a heading and controls).
        for (String selector : descriptionSelector.split(", ")) {
            Element body = doc.selectFirst(selector);
            if (body == null || body.tagName().equals("meta")) continue;
            for (Element block : body.select("p, li, div, h1, h2, h3, h4, h5, h6")) block.appendText("\n");
            description = body.wholeText().replace(' ', ' ').replaceAll("[ \\t]+", " ")
                    .replaceAll(" *\\n *", "\n").replaceAll("\\n{3,}", "\n\n").trim();
            if (!description.isEmpty()) break;
        }
        // Only trust generic page metadata once the page has identified the package.
        if (description.isEmpty() && canonical != null) {
            Element meta = doc.selectFirst("meta[property=og:description], meta[name=description]");
            if (meta != null) description = meta.attr("content").trim();
        }
        description = IntroductionFilter.clean(description);
        if (description.isEmpty()) throw new IOException("未找到游戏介绍");

        Set<String> pictures = new LinkedHashSet<>();
        for (Element img : doc.select(screenshotsSelector)) {
            Element link = img.closest("a.screenshots-item[href], a.screenshot[href]");
            String src = link == null ? "" : webUrl(link, "href");
            for (String attr : new String[]{"data-original", "data-src", "src"}) {
                if (!src.isEmpty()) break;
                src = webUrl(img, attr);
            }
            if (!src.isEmpty()) pictures.add(src);
        }
        result.setAppIntroduction(description);
        result.setAppPictures(new ArrayList<>(pictures));
    }

    private static String webUrl(Element element, String attribute) {
        if (element.attr(attribute).trim().isEmpty()) return "";
        String url = element.absUrl(attribute);
        return url.startsWith("https://") || url.startsWith("http://") ? url : "";
    }
}
