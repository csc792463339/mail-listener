package cc.csc.mail.inbox;

public record CachedMail(
        String inbox,
        String from,
        String subject,
        String receivedAt,
        String body
) {
}
