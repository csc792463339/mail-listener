package cc.csc.mail.inbox;

public record RecentMailItem(
        String account,
        String from,
        String subject,
        String receivedAt,
        String preview,
        String body,
        String bodyType,
        String sanitizedHtml
) {
}
