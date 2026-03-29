# Mail Listener

Spring Boot service for listening to multiple Mailu mailboxes over IMAP TLS and printing new-mail logs in the background.

## Features

- Multiple mailbox accounts from `application.yml`
- IMAP TLS listener against Mailu
- One background listener per mailbox
- Logs sender, subject, received time, and a plain-text preview when a new email arrives
- Caches the newest received mail per inbox in memory
- Merges all inboxes into a dashboard showing the latest 20 newly received mails
- Exposes `GET /api/mail/latest` to read the newest mail body or a six-digit verification code
- Exposes `GET /api/mail/recent` for the aggregated recent-mail feed
- Automatic reconnect after disconnects

## Configuration

Edit [src/main/resources/application.yml](/Users/csc/IdeaProjects/mail/src/main/resources/application.yml) and replace the sample accounts with your own mailbox list.

Example:


This version includes SMTP settings in configuration for future send-mail support, but it only implements receiving and logging.

## Run

```bash
mvn spring-boot:run
```

## Dashboard

Open [mail/recent](http://localhost:8080/mail/recent) after the application starts.

The dashboard:

- shows only emails received after the service starts
- merges all monitored inboxes into a single list
- displays the latest 20 messages in descending received-time order
- refreshes automatically every 5 seconds

## HTTP API
