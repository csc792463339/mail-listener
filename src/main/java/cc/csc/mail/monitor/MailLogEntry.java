package cc.csc.mail.monitor;

public record MailLogEntry(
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
