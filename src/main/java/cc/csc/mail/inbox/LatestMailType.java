package cc.csc.mail.inbox;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

public enum LatestMailType {
    BODY,
    CODE;

    public static LatestMailType fromValue(String value) {
        if (value == null || value.isBlank()) {
            throw invalidType();
        }
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
            case "BODY" -> BODY;
            case "CODE" -> CODE;
            default -> throw invalidType();
        };
    }

    private static ResponseStatusException invalidType() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "type must be one of: body, code");
    }
}
