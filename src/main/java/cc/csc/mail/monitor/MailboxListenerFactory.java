package cc.csc.mail.monitor;

import cc.csc.mail.config.MailMonitorProperties.MailboxAccountProperties;

public interface MailboxListenerFactory {

    MailboxListenerTask create(MailboxAccountProperties account);
}
