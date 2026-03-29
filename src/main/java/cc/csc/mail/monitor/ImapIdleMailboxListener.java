package cc.csc.mail.monitor;

import cc.csc.mail.config.MailMonitorProperties.ImapProperties;
import cc.csc.mail.config.MailMonitorProperties.MailboxAccountProperties;
import cc.csc.mail.inbox.CachedMail;
import cc.csc.mail.inbox.LatestMailCacheService;
import cc.csc.mail.inbox.RecentMailFeedService;
import cc.csc.mail.inbox.RecentMailItem;
import com.sun.mail.imap.IMAPFolder;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.FetchProfile;
import jakarta.mail.Folder;
import jakarta.mail.FolderClosedException;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.event.MessageCountAdapter;
import jakarta.mail.event.MessageCountEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;

public class ImapIdleMailboxListener implements MailboxListenerTask {

    private static final Logger logger = LoggerFactory.getLogger(ImapIdleMailboxListener.class);

    private final MailboxAccountProperties account;
    private final String password;
    private final ImapProperties imapProperties;
    private final MailMessageParser parser;
    private final LatestMailCacheService latestMailCacheService;
    private final RecentMailFeedService recentMailFeedService;
    private final AtomicBoolean running = new AtomicBoolean(true);

    private volatile Store store;
    private volatile IMAPFolder folder;
    private volatile long lastSeenUid = -1;

    public ImapIdleMailboxListener(
            MailboxAccountProperties account,
            String password,
            ImapProperties imapProperties,
            MailMessageParser parser,
            LatestMailCacheService latestMailCacheService,
            RecentMailFeedService recentMailFeedService
    ) {
        this.account = account;
        this.password = password;
        this.imapProperties = imapProperties;
        this.parser = parser;
        this.latestMailCacheService = latestMailCacheService;
        this.recentMailFeedService = recentMailFeedService;
    }

    @Override
    public String accountName() {
        return account.displayName();
    }

    @Override
    public void stop() {
        running.set(false);
        closeResources();
    }

    @Override
    public void run() {
        while (running.get() && !Thread.currentThread().isInterrupted()) {
            try {
                monitorInbox();
            } catch (AuthenticationFailedException ex) {
                logger.error("IMAP authentication failed for account {}", account.displayName(), ex);
                sleepBeforeReconnect();
            } catch (FolderClosedException ex) {
                if (running.get()) {
                    logger.warn("IMAP folder closed for account {}, reconnecting", account.displayName(), ex);
                    sleepBeforeReconnect();
                }
            } catch (MessagingException ex) {
                if (running.get()) {
                    logger.warn("IMAP listener error for account {}, reconnecting", account.displayName(), ex);
                    sleepBeforeReconnect();
                }
            } catch (Exception ex) {
                if (running.get()) {
                    logger.warn("Unexpected listener error for account {}, reconnecting", account.displayName(), ex);
                    sleepBeforeReconnect();
                }
            }
        }
    }

    private void monitorInbox() throws MessagingException, IOException {
        Session session = Session.getInstance(buildSessionProperties());
        Store localStore = session.getStore("imaps");
        IMAPFolder localFolder = null;

        try {
            localStore.connect(
                    imapProperties.getHost(),
                    imapProperties.getPort(),
                    account.getUsername(),
                    password
            );
            localFolder = (IMAPFolder) localStore.getFolder("INBOX");
            localFolder.open(Folder.READ_ONLY);

            this.store = localStore;
            this.folder = localFolder;

            registerMessageListener(localFolder);
            initializeWatermark(localFolder);
            logInboxBaseline(localFolder);
            logger.info(
                    "Started IMAP listener for account {} on {}:{}",
                    account.displayName(),
                    imapProperties.getHost(),
                    imapProperties.getPort()
            );

            while (running.get() && localFolder.isOpen()) {
                logger.debug("Entering IMAP IDLE for account {}", account.displayName());
                localFolder.idle();
                logger.debug("IMAP IDLE returned for account {}", account.displayName());
            }
        } finally {
            closeFolderQuietly(localFolder);
            closeStoreQuietly(localStore);
            this.folder = null;
            this.store = null;
        }
    }

    void initializeWatermark(IMAPFolder localFolder) throws MessagingException {
        if (lastSeenUid >= 0) {
            return;
        }
        int messageCount = localFolder.getMessageCount();
        if (messageCount == 0) {
            lastSeenUid = 0;
            return;
        }
        Message latestMessage = localFolder.getMessage(messageCount);
        long latestUid = localFolder.getUID(latestMessage);
        lastSeenUid = Math.max(latestUid, 0);
    }

    private void registerMessageListener(IMAPFolder localFolder) {
        localFolder.addMessageCountListener(new MessageCountAdapter() {
            @Override
            public void messagesAdded(MessageCountEvent event) {
                try {
                    handleAddedMessages(localFolder, event.getMessages());
                } catch (MessagingException ex) {
                    logger.warn("Failed to process IMAP added-message event for account {}", account.displayName(), ex);
                }
            }
        });
    }

    private void logInboxBaseline(IMAPFolder localFolder) throws MessagingException {
        int messageCount = localFolder.getMessageCount();
        long uidNext = safeUidNext(localFolder);
        logger.info(
                "INBOX baseline account={} messageCount={} latestUid={} uidNext={}",
                account.displayName(),
                messageCount,
                lastSeenUid,
                uidNext >= 0 ? uidNext : -1
        );
    }

    synchronized void handleAddedMessages(IMAPFolder localFolder, Message[] addedMessages) throws MessagingException {
        if (addedMessages == null || addedMessages.length == 0) {
            logger.info("Received IMAP added-message event with no messages for account {}", account.displayName());
            return;
        }

        logger.info(
                "Received IMAP added-message event account={} messages={}",
                account.displayName(),
                addedMessages.length
        );

        FetchProfile fetchProfile = new FetchProfile();
        fetchProfile.add(FetchProfile.Item.ENVELOPE);
        fetchProfile.add(FetchProfile.Item.CONTENT_INFO);
        localFolder.fetch(addedMessages, fetchProfile);

        Arrays.sort(addedMessages, Comparator.comparingLong(message -> safeUid(localFolder, message)));
        for (Message message : addedMessages) {
            long uid = safeUid(localFolder, message);
            if (uid <= lastSeenUid) {
                logger.debug(
                        "Skipping IMAP event message account={} uid={} lastSeenUid={}",
                        account.displayName(),
                        uid,
                        lastSeenUid
                );
                continue;
            }
            lastSeenUid = uid;
            logMessage(message);
        }
    }

    private void logMessage(Message message) {
        try {
            MailLogEntry entry = parser.parse(account.displayName(), message);
            logger.info(
                    "New mail account={} from={} subject={} receivedAt={} preview={}",
                    entry.account(),
                    entry.from(),
                    entry.subject(),
                    entry.receivedAt(),
                    entry.preview()
            );
            latestMailCacheService.store(new CachedMail(
                    entry.account(),
                    entry.from(),
                    entry.subject(),
                    entry.receivedAt(),
                    entry.body()
            ));
            recentMailFeedService.store(new RecentMailItem(
                    entry.account(),
                    entry.from(),
                    entry.subject(),
                    entry.receivedAt(),
                    entry.preview(),
                    entry.body(),
                    entry.bodyType(),
                    entry.sanitizedHtml()
            ));
        } catch (Exception ex) {
            logger.warn("Failed to parse incoming mail for account {}", account.displayName(), ex);
        }
    }

    private long uidOf(Message message) {
        try {
            IMAPFolder activeFolder = folder;
            if (activeFolder == null) {
                return -1;
            }
            return activeFolder.getUID(message);
        } catch (MessagingException ex) {
            logger.debug("Failed to read message UID for account {}", account.displayName(), ex);
            return -1;
        }
    }

    private long safeUidNext(IMAPFolder localFolder) {
        try {
            return localFolder.getUIDNext();
        } catch (MessagingException ex) {
            logger.debug("Failed to read UIDNEXT for account {}", account.displayName(), ex);
            return -1;
        }
    }

    private long safeUid(IMAPFolder localFolder, Message message) {
        try {
            return localFolder.getUID(message);
        } catch (MessagingException ex) {
            logger.warn("Failed to read UID for incoming message on account {}", account.displayName(), ex);
            return -1;
        }
    }

    private Properties buildSessionProperties() {
        Properties properties = new Properties();
        properties.setProperty("mail.store.protocol", "imaps");
        properties.setProperty("mail.imaps.ssl.enable", "true");
        properties.setProperty("mail.imaps.host", imapProperties.getHost());
        properties.setProperty("mail.imaps.port", String.valueOf(imapProperties.getPort()));
        properties.setProperty("mail.imaps.connectiontimeout", String.valueOf(imapProperties.getConnectionTimeout().toMillis()));
        properties.setProperty("mail.imaps.timeout", String.valueOf(imapProperties.getReadTimeout().toMillis()));
        properties.setProperty("mail.imaps.writetimeout", String.valueOf(imapProperties.getWriteTimeout().toMillis()));
        return properties;
    }

    private void sleepBeforeReconnect() {
        Duration delay = imapProperties.getReconnectDelay();
        try {
            Thread.sleep(delay.toMillis());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private void closeResources() {
        closeFolderQuietly(folder);
        closeStoreQuietly(store);
    }

    private void closeFolderQuietly(IMAPFolder localFolder) {
        if (localFolder == null) {
            return;
        }
        try {
            if (localFolder.isOpen()) {
                localFolder.close(false);
            }
        } catch (MessagingException ex) {
            logger.debug("Failed to close IMAP folder for account {}", account.displayName(), ex);
        }
    }

    private void closeStoreQuietly(Store localStore) {
        if (localStore == null) {
            return;
        }
        try {
            localStore.close();
        } catch (MessagingException ex) {
            logger.debug("Failed to close IMAP store for account {}", account.displayName(), ex);
        }
    }
}
