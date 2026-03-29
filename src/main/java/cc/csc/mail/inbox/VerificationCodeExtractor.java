package cc.csc.mail.inbox;

import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class VerificationCodeExtractor {

    private static final Pattern SIX_DIGIT_PATTERN = Pattern.compile("(?<!\\d)(\\d{6})(?!\\d)");

    public String extract(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        Matcher matcher = SIX_DIGIT_PATTERN.matcher(body);
        if (!matcher.find()) {
            return "";
        }
        return matcher.group(1);
    }
}
