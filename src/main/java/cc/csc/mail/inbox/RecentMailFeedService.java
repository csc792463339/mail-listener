package cc.csc.mail.inbox;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class RecentMailFeedService {

    private static final int MAX_ITEMS = 20;
    private static final Comparator<StoredRecentMail> RECENT_FIRST = Comparator
            .comparing(StoredRecentMail::receivedAt, Comparator.reverseOrder())
            .thenComparing(Comparator.comparingLong(StoredRecentMail::sequence).reversed());

    private final AtomicLong sequence = new AtomicLong();
    private final List<StoredRecentMail> items = new ArrayList<>();

    public synchronized void store(RecentMailItem item) {
        items.add(new StoredRecentMail(item, parseReceivedAt(item.receivedAt()), sequence.incrementAndGet()));
        items.sort(RECENT_FIRST);
        if (items.size() > MAX_ITEMS) {
            items.subList(MAX_ITEMS, items.size()).clear();
        }
    }

    public synchronized List<RecentMailItem> recent() {
        return items.stream()
                .map(StoredRecentMail::item)
                .toList();
    }

    private Instant parseReceivedAt(String receivedAt) {
        if (receivedAt == null || receivedAt.isBlank()) {
            return Instant.EPOCH;
        }
        try {
            return Instant.parse(receivedAt);
        } catch (DateTimeParseException ex) {
            return Instant.EPOCH;
        }
    }

    private record StoredRecentMail(
            RecentMailItem item,
            Instant receivedAt,
            long sequence
    ) {
    }
}
