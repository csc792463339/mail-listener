package cc.csc.mail.monitor;

import cc.csc.mail.config.MailMonitorProperties;
import cc.csc.mail.config.MailMonitorProperties.MailboxAccountProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class MailMonitoringLifecycle implements SmartLifecycle {

    private static final Logger logger = LoggerFactory.getLogger(MailMonitoringLifecycle.class);

    private final MailMonitorProperties properties;
    private final MailboxListenerFactory listenerFactory;

    private final List<MailboxListenerTask> listeners = new ArrayList<>();
    private volatile ExecutorService executorService;
    private volatile boolean running;

    public MailMonitoringLifecycle(
            MailMonitorProperties properties,
            MailboxListenerFactory listenerFactory
    ) {
        this.properties = properties;
        this.listenerFactory = listenerFactory;
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }

        if (!properties.isEnabled()) {
            logger.info("Mail monitoring is disabled by configuration");
            running = true;
            return;
        }

        List<MailboxAccountProperties> accounts = properties.getAccounts();
        if (accounts.isEmpty()) {
            logger.warn("No mailbox accounts configured, listener startup skipped");
            running = true;
            return;
        }

        executorService = Executors.newFixedThreadPool(accounts.size(), new MailThreadFactory());
        listeners.clear();

        for (MailboxAccountProperties account : accounts) {
            MailboxListenerTask task = listenerFactory.create(account);
            listeners.add(task);
            executorService.submit(task);
            logger.info("Submitted IMAP listener for account {}", task.accountName());
        }

        running = true;
    }

    @Override
    public synchronized void stop() {
        stop(() -> {
        });
    }

    @Override
    public synchronized void stop(Runnable callback) {
        if (!running) {
            callback.run();
            return;
        }

        for (MailboxListenerTask listener : listeners) {
            listener.stop();
        }

        ExecutorService currentExecutor = executorService;
        if (currentExecutor != null) {
            currentExecutor.shutdownNow();
            try {
                if (!currentExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                    logger.warn("Timed out waiting for IMAP listener threads to stop");
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }

        listeners.clear();
        executorService = null;
        running = false;
        callback.run();
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }

    @Override
    public boolean isAutoStartup() {
        return true;
    }

    private static final class MailThreadFactory implements ThreadFactory {

        private final AtomicInteger sequence = new AtomicInteger(1);

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable);
            thread.setName("imap-listener-" + sequence.getAndIncrement());
            return thread;
        }
    }
}
