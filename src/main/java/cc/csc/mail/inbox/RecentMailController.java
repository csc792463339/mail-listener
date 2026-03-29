package cc.csc.mail.inbox;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/mail")
public class RecentMailController {

    private final RecentMailFeedService recentMailFeedService;

    public RecentMailController(RecentMailFeedService recentMailFeedService) {
        this.recentMailFeedService = recentMailFeedService;
    }

    @GetMapping("/recent")
    public List<RecentMailItem> recentMail() {
        return recentMailFeedService.recent();
    }
}
