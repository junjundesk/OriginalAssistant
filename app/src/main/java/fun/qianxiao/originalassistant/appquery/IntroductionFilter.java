package fun.qianxiao.originalassistant.appquery;

import java.util.regex.Pattern;

/** Keep contact and promotional links out of the introduction used for posting. */
final class IntroductionFilter {
    private static final Pattern URL_PATTERN = Pattern.compile(
            "(?i).*(https?://|www\\.|\\b[a-z0-9][a-z0-9.-]*\\.(com|net|org|cn|io|co|me|app|dev|gg|tv|xyz|site|top|vip|club|info|biz|us|uk|jp|kr|de|fr|ru|br|in)(/|\\b)).*"
    );
    private static final Pattern CONTACT_LINE_PATTERN = Pattern.compile(
            "(?i).*(联系方式|联系我|联系我们|联系作者|联系开发者|客服|邮箱|邮件|电子邮件|官网|官方网站|网站|网址|"
                    + "QQ\\s*群|QQ群|QQ群号|QQ\\s*[:：]?\\s*\\d{5,}|微信|公众号|WeChat|Telegram|Discord|WhatsApp|"
                    + "Facebook|Twitter|Instagram|TikTok|YouTube|Line\\s*[:：]|电话|手机号|Tel\\b|Phone\\b|Email\\b|E-mail\\b|"
                    + "Contact\\b|Support\\b).*"
    );

    static String clean(String text) {
        StringBuilder result = new StringBuilder();
        for (String line : text.split("\\r?\\n")) {
            line = line.trim();
            if (line.contains("@") || URL_PATTERN.matcher(line).matches() || CONTACT_LINE_PATTERN.matcher(line).matches()) continue;
            if (result.length() > 0) result.append('\n');
            result.append(line);
        }
        return result.toString().replaceAll("\\n{3,}", "\n\n").trim();
    }
}
