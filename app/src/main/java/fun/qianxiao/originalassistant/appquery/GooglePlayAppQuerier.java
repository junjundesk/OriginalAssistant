package fun.qianxiao.originalassistant.appquery;

import android.text.TextUtils;

import org.apache.commons.text.StringEscapeUtils;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import fun.qianxiao.originalassistant.api.appquery.GooglePlayAppQueryApi;
import fun.qianxiao.originalassistant.bean.AnalysisResult;
import fun.qianxiao.originalassistant.manager.AppQueryManager;
import io.reactivex.rxjava3.core.Observable;
import okhttp3.ResponseBody;

/**
 * Google Play app query.
 *
 * Keep the original class name to reduce file churn. The implementation now
 * fetches Google Play details by package name.
 *
 * @Author QianXiao
 * @Date 2023/4/19
 */
public class GooglePlayAppQuerier extends AbstractAppQuerier<GooglePlayAppQueryApi, ResponseBody> {
    private static final String GOOGLE_PLAY_LANG = "zh_CN";
    private static final String GOOGLE_PLAY_COUNTRY = "US";
    private static final Pattern DESCRIPTION_PATTERN = Pattern.compile(
            "<div[^>]*data-g-id=[\"']description[\"'][^>]*>(.*?)</div>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );
    private static final Pattern META_DESCRIPTION_PATTERN = Pattern.compile(
            "<meta[^>]*(?:name|property)=[\"'](?:description|og:description)[\"'][^>]*content=[\"']([^\"']*)[\"'][^>]*>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    @Override
    protected AppQueryManager.AppQueryChannel getFromChannel() {
        return AppQueryManager.AppQueryChannel.GOOGLE_PLAY;
    }

    @Override
    protected Observable<ResponseBody> search(String appName, String packageName) {
        if (TextUtils.isEmpty(packageName)) {
            return Observable.error(new Exception(getApiName() + ": packageName is empty"));
        }
        return getApi().detail(packageName, GOOGLE_PLAY_LANG, GOOGLE_PLAY_COUNTRY);
    }

    @Override
    protected Observable<ResponseBody> searchResponseAnalysisAndDetail(ResponseBody searchResponse, AnalysisResult analysisResult) {
        return Observable.just(searchResponse);
    }

    @Override
    protected void detailResponseAnalysis(ResponseBody detailResponse, AnalysisResult analysisResult) {
        try {
            String html = detailResponse.string();
            String description = extractDescription(html);
            List<String> screenshots = extractScreenshots(html);

            if (TextUtils.isEmpty(description)) {
                analysisResult.setErrorMsg(analysisResult.getApi() + ": description not found");
                return;
            }

            analysisResult.getAppQueryResult().setAppIntroduction(description);
            analysisResult.getAppQueryResult().setAppPictures(screenshots);
            analysisResult.setSuccess(true);
        } catch (IOException e) {
            analysisResult.setErrorMsg(analysisResult.getApi() + ": " + e.getMessage());
        }
    }

    private String extractDescription(String html) {
        Matcher matcher = DESCRIPTION_PATTERN.matcher(html);
        if (matcher.find()) {
            return IntroductionFilter.clean(htmlToPlainText(matcher.group(1)));
        }

        matcher = META_DESCRIPTION_PATTERN.matcher(html);
        if (matcher.find()) {
            return IntroductionFilter.clean(StringEscapeUtils.unescapeHtml4(matcher.group(1)).trim());
        }
        return "";
    }

    static List<String> extractScreenshots(String html) {
        Document doc = Jsoup.parse(html, "https://play.google.com/");
        Set<String> result = new LinkedHashSet<>();
        for (Element image : doc.select("img[data-screenshot-index], [data-screenshot-index] img, img[alt*=屏幕截图], img[alt*=screenshot]")) {
            String src = image.absUrl("src");
            if (src.startsWith("https://") || src.startsWith("http://")) result.add(src);
        }
        if (result.isEmpty()) {
            Element cover = doc.selectFirst("meta[property=og:image][content]");
            if (cover != null && !cover.absUrl("content").isEmpty()) result.add(cover.absUrl("content"));
        }
        return new ArrayList<>(result);
    }

    private String htmlToPlainText(String html) {
        String text = html
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</p\\s*>", "\n")
                .replaceAll("<[^>]+>", "");
        text = StringEscapeUtils.unescapeHtml4(text);
        text = text.replace('\u00A0', ' ');
        text = text.replaceAll("[ \\t\\x0B\\f\\r]+", " ");
        text = text.replaceAll("\\n[ \\t]+", "\n");
        text = text.replaceAll("\\n{3,}", "\n\n");
        return text.trim();
    }

}
