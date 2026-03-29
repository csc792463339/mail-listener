package cc.csc.mail.monitor;

public interface MailboxListenerTask extends Runnable {

    String accountName();

    void stop();
}
