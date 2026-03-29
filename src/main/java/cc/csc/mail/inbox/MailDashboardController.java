package cc.csc.mail.inbox;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class MailDashboardController {

    @GetMapping({"/index", "/mail/recent"})
    public String dashboard() {
        return "forward:/index.html";
    }
}
