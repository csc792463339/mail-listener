package cc.csc.mail.monitor;

import cc.csc.mail.config.MailMonitorProperties;
import cc.csc.mail.config.MailMonitorProperties.MailboxAccountProperties;
import cc.csc.mail.inbox.LatestMailCacheService;
import cc.csc.mail.inbox.RecentMailFeedService;
import org.springframework.stereotype.Component;

@Component
public class DefaultMailboxListenerFactory implements MailboxListenerFactory {

    private final MailMonitorProperties properties;
    private final MailMessageParser parser;
    private final LatestMailCacheService latestMailCacheService;
    private final RecentMailFeedService recentMailFeedService;

    public DefaultMailboxListenerFactory(
            MailMonitorProperties properties,
            MailMessageParser parser,
            LatestMailCacheService latestMailCacheService,
            RecentMailFeedService recentMailFeedService
    ) {
        this.properties = properties;
        this.parser = parser;
        this.latestMailCacheService = latestMailCacheService;
        this.recentMailFeedService = recentMailFeedService;
    }

    @Override
    public MailboxListenerTask create(MailboxAccountProperties account) {
        return new ImapIdleMailboxListener(
                account,
                properties.getPassword(),
                properties.getImap(),
                parser,
                latestMailCacheService,
                recentMailFeedService
        );
    }
}
