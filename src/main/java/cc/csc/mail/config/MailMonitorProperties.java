package cc.csc.mail.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Validated
@ConfigurationProperties(prefix = "mail.monitor")
public class MailMonitorProperties {

    private boolean enabled = true;

    @Valid
    private final ImapProperties imap = new ImapProperties();

    @Valid
    private final SmtpProperties smtp = new SmtpProperties();

    @NotEmpty
    @Valid
    private List<MailboxAccountProperties> accounts = new ArrayList<>();

    @NotBlank
    private String password;

    @Min(32)
    private int previewLength = 240;

    public ImapProperties getImap() {
        return imap;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public SmtpProperties getSmtp() {
        return smtp;
    }

    public List<MailboxAccountProperties> getAccounts() {
        return accounts;
    }

    public void setAccounts(List<MailboxAccountProperties> accounts) {
        this.accounts = accounts;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public int getPreviewLength() {
        return previewLength;
    }

    public void setPreviewLength(int previewLength) {
        this.previewLength = previewLength;
    }

    public static class ImapProperties {

        @NotBlank
        private String host;

        @Min(1)
        private int port = 993;

        private Duration connectionTimeout = Duration.ofSeconds(10);

        private Duration readTimeout = Duration.ofSeconds(30);

        private Duration writeTimeout = Duration.ofSeconds(30);

        private Duration reconnectDelay = Duration.ofSeconds(10);

        public String getHost() {
            return host;
        }

        public void setHost(String host) {
            this.host = host;
        }

        public int getPort() {
            return port;
        }

        public void setPort(int port) {
            this.port = port;
        }

        public Duration getConnectionTimeout() {
            return connectionTimeout;
        }

        public void setConnectionTimeout(Duration connectionTimeout) {
            this.connectionTimeout = connectionTimeout;
        }

        public Duration getReadTimeout() {
            return readTimeout;
        }

        public void setReadTimeout(Duration readTimeout) {
            this.readTimeout = readTimeout;
        }

        public Duration getWriteTimeout() {
            return writeTimeout;
        }

        public void setWriteTimeout(Duration writeTimeout) {
            this.writeTimeout = writeTimeout;
        }

        public Duration getReconnectDelay() {
            return reconnectDelay;
        }

        public void setReconnectDelay(Duration reconnectDelay) {
            this.reconnectDelay = reconnectDelay;
        }
    }

    public static class SmtpProperties {

        @NotBlank
        private String host;

        @Min(1)
        private int port = 465;

        public String getHost() {
            return host;
        }

        public void setHost(String host) {
            this.host = host;
        }

        public int getPort() {
            return port;
        }

        public void setPort(int port) {
            this.port = port;
        }
    }

    public static class MailboxAccountProperties {

        @NotBlank
        private String username;

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String displayName() {
            return username;
        }
    }
}
