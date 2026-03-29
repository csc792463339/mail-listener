package cc.csc.mail.inbox;

import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
public class LatestMailCacheService {

    private final VerificationCodeExtractor verificationCodeExtractor;
    private final ConcurrentMap<String, CachedMail> latestMailByInbox = new ConcurrentHashMap<>();

    public LatestMailCacheService(VerificationCodeExtractor verificationCodeExtractor) {
        this.verificationCodeExtractor = verificationCodeExtractor;
    }

    public void store(CachedMail cachedMail) {
        latestMailByInbox.put(normalizeInbox(cachedMail.inbox()), cachedMail);
    }

    public String consume(String inbox, LatestMailType type) {
        CachedMail cachedMail = latestMailByInbox.remove(normalizeInbox(inbox));
        if (cachedMail == null) {
            return "";
        }
        return switch (type) {
            case BODY -> cachedMail.body();
            case CODE -> verificationCodeExtractor.extract(cachedMail.body());
        };
    }

    private String normalizeInbox(String inbox) {
        return inbox == null ? "" : inbox.trim().toLowerCase(Locale.ROOT);
    }
}
