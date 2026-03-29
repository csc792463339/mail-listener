package cc.csc.mail.inbox;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/mail")
public class LatestMailController {

    private final LatestMailCacheService latestMailCacheService;

    public LatestMailController(LatestMailCacheService latestMailCacheService) {
        this.latestMailCacheService = latestMailCacheService;
    }

    @GetMapping(value = "/latest", produces = MediaType.TEXT_PLAIN_VALUE)
    public String latestMail(
            @RequestParam String inbox,
            @RequestParam String type
    ) {
        return latestMailCacheService.consume(inbox, LatestMailType.fromValue(type));
    }
}
