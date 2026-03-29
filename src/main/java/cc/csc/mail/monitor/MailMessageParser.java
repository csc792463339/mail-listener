package cc.csc.mail.monitor;

import jakarta.mail.Address;
import jakarta.mail.BodyPart;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.InternetAddress;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Objects;
import java.util.regex.Pattern;

@Component
public class MailMessageParser {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern DANGEROUS_STYLE = Pattern.compile(
            "(?i)(expression\\s*\\(|javascript:|vbscript:|@import|behavior\\s*:|-moz-binding|data\\s*:\\s*text/html)"
    );
    private static final Safelist HTML_SAFE_LIST = buildHtmlSafelist();

    private final int previewLength;

    public MailMessageParser(@Value("${mail.monitor.preview-length:240}") int previewLength) {
        this.previewLength = previewLength;
    }

    public MailLogEntry parse(String accountName, Message message) throws MessagingException, IOException {
        String from = formatFrom(message.getFrom());
        String subject = defaultIfBlank(message.getSubject(), "(no subject)");
        Date receivedDate = Objects.requireNonNullElse(message.getReceivedDate(), message.getSentDate());
        String receivedAt = receivedDate == null ? "-" : receivedDate.toInstant().toString();
        ExtractedBody extractedBody = extractBody(message);
        String body = sanitizeBody(extractedBody.plainText());
        String sanitizedHtml = sanitizeHtml(extractedBody.html());
        String bodyType = sanitizedHtml.isBlank() ? "text" : "html";
        if (body.isBlank() && !sanitizedHtml.isBlank()) {
            body = sanitizeBody(stripHtml(sanitizedHtml));
        }
        String preview = buildPreview(body);

        return new MailLogEntry(accountName, from, subject, receivedAt, preview, body, bodyType, sanitizedHtml);
    }

    String buildPreview(String rawText) {
        String normalized = normalizeWhitespace(rawText);
        if (normalized.isEmpty()) {
            return "(no text content)";
        }
        if (normalized.length() <= previewLength) {
            return normalized;
        }
        int endIndex = Math.max(0, previewLength - 3);
        return normalized.substring(0, endIndex) + "...";
    }

    private String formatFrom(Address[] addresses) {
        if (addresses == null || addresses.length == 0) {
            return "(unknown sender)";
        }
        Address first = addresses[0];
        if (first instanceof InternetAddress internetAddress) {
            return internetAddress.toUnicodeString();
        }
        return first.toString();
    }

    private ExtractedBody extractBody(Part part) throws MessagingException, IOException {
        if (isTextPlain(part)) {
            Object content = part.getContent();
            return content instanceof String text ? new ExtractedBody(text, "") : ExtractedBody.empty();
        }
        if (isTextHtml(part)) {
            Object content = part.getContent();
            return content instanceof String html ? new ExtractedBody(stripHtml(html), html) : ExtractedBody.empty();
        }
        if (part.isMimeType("multipart/alternative")) {
            return extractAlternativeBody((Multipart) part.getContent());
        }
        if (part.isMimeType("multipart/*")) {
            return extractMultipartBody((Multipart) part.getContent());
        }
        Object content = part.getContent();
        if (content instanceof byte[] bytes) {
            return new ExtractedBody(new String(bytes, StandardCharsets.UTF_8), "");
        }
        return ExtractedBody.empty();
    }

    private ExtractedBody extractAlternativeBody(Multipart multipart) throws MessagingException, IOException {
        String plainText = "";
        String htmlText = "";
        for (int index = 0; index < multipart.getCount(); index++) {
            BodyPart bodyPart = multipart.getBodyPart(index);
            if (isAttachment(bodyPart)) {
                continue;
            }
            if (isTextPlain(bodyPart)) {
                ExtractedBody nestedBody = extractBody(bodyPart);
                if (!nestedBody.plainText().isBlank()) {
                    plainText = nestedBody.plainText();
                }
                continue;
            }
            if (isTextHtml(bodyPart)) {
                ExtractedBody nestedBody = extractBody(bodyPart);
                if (htmlText.isBlank() && !nestedBody.html().isBlank()) {
                    htmlText = nestedBody.html();
                }
                continue;
            }
            ExtractedBody nestedBody = extractBody(bodyPart);
            if (plainText.isBlank() && nestedBody.html().isBlank() && !nestedBody.plainText().isBlank()) {
                plainText = nestedBody.plainText();
            }
            if (htmlText.isBlank() && !nestedBody.html().isBlank()) {
                htmlText = nestedBody.html();
            }
        }
        return new ExtractedBody(plainText, htmlText);
    }

    private ExtractedBody extractMultipartBody(Multipart multipart) throws MessagingException, IOException {
        StringBuilder plainContent = new StringBuilder();
        StringBuilder htmlContent = new StringBuilder();
        for (int index = 0; index < multipart.getCount(); index++) {
            BodyPart bodyPart = multipart.getBodyPart(index);
            if (isAttachment(bodyPart)) {
                continue;
            }
            ExtractedBody section = extractBody(bodyPart);
            appendSection(plainContent, section.plainText(), "\n\n");
            appendSection(htmlContent, section.html(), "\n");
        }
        return new ExtractedBody(plainContent.toString(), htmlContent.toString());
    }

    private void appendSection(StringBuilder content, String section, String separator) {
        if (section == null || section.isBlank()) {
            return;
        }
        if (!content.isEmpty()) {
            content.append(separator);
        }
        content.append(section);
    }

    private boolean isAttachment(Part part) throws MessagingException {
        String disposition = part.getDisposition();
        return Part.ATTACHMENT.equalsIgnoreCase(disposition);
    }

    private boolean isTextPlain(Part part) throws MessagingException {
        return part.isMimeType("text/plain") && !isAttachment(part);
    }

    private boolean isTextHtml(Part part) throws MessagingException {
        return part.isMimeType("text/html") && !isAttachment(part);
    }

    private String sanitizeHtml(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }

        Document.OutputSettings outputSettings = new Document.OutputSettings().prettyPrint(false);
        String cleaned = Jsoup.clean(html, "", HTML_SAFE_LIST, outputSettings);
        Document document = Jsoup.parseBodyFragment(cleaned);
        document.outputSettings().prettyPrint(false);

        for (Element element : document.select("[style]")) {
            String safeStyle = sanitizeInlineStyle(element.attr("style"));
            if (safeStyle.isBlank()) {
                element.removeAttr("style");
                continue;
            }
            element.attr("style", safeStyle);
        }

        for (Element link : document.select("a[href]")) {
            link.attr("rel", "noopener noreferrer nofollow");
            if (!link.hasAttr("target")) {
                link.attr("target", "_blank");
            }
        }

        return document.body().html().trim();
    }

    private String sanitizeInlineStyle(String style) {
        if (style == null) {
            return "";
        }
        String normalized = style.trim();
        if (normalized.isBlank()) {
            return "";
        }
        if (DANGEROUS_STYLE.matcher(normalized).find()) {
            return "";
        }
        return normalized;
    }

    private String stripHtml(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        Document document = Jsoup.parse(html);
        document.outputSettings().prettyPrint(false);
        return document.text().replace('\u00A0', ' ');
    }

    private String normalizeWhitespace(String text) {
        if (text == null) {
            return "";
        }
        return WHITESPACE.matcher(text).replaceAll(" ").trim();
    }

    private String sanitizeBody(String text) {
        if (text == null) {
            return "";
        }
        return text
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .trim();
    }

    private String defaultIfBlank(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value;
    }

    private static Safelist buildHtmlSafelist() {
        return Safelist.relaxed()
                .addAttributes(":all", "style", "class", "align", "valign", "width", "height", "bgcolor", "role")
                .addAttributes("a", "target", "rel", "title")
                .addAttributes("img", "alt", "title")
                .addAttributes("td", "colspan", "rowspan")
                .addAttributes("th", "colspan", "rowspan")
                .addProtocols("a", "href", "http", "https", "mailto")
                .addProtocols("img", "src", "http", "https", "data", "cid");
    }

    private record ExtractedBody(String plainText, String html) {
        private static ExtractedBody empty() {
            return new ExtractedBody("", "");
        }
    }
}
