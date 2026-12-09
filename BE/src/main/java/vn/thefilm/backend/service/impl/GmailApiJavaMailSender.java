package vn.thefilm.backend.service.impl;

import jakarta.mail.Address;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Properties;
import org.springframework.http.MediaType;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

public class GmailApiJavaMailSender implements JavaMailSender {
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String SEND_URL = "https://gmail.googleapis.com/gmail/v1/users/me/messages/send";

    private final RestClient restClient;
    private final String clientId;
    private final String clientSecret;
    private final String refreshToken;
    private volatile AccessToken accessToken;

    public GmailApiJavaMailSender(RestClient restClient, String clientId, String clientSecret, String refreshToken) {
        this.restClient = restClient;
        this.clientId = requireConfigured("GMAIL_API_CLIENT_ID", clientId);
        this.clientSecret = requireConfigured("GMAIL_API_CLIENT_SECRET", clientSecret);
        this.refreshToken = requireConfigured("GMAIL_API_REFRESH_TOKEN", refreshToken);
    }

    @Override
    public MimeMessage createMimeMessage() {
        return new MimeMessage(Session.getInstance(new Properties()));
    }

    @Override
    public MimeMessage createMimeMessage(java.io.InputStream content) {
        try {
            return new MimeMessage(Session.getInstance(new Properties()), content);
        } catch (MessagingException exception) {
            throw new MailParseException("Could not parse MIME message.", exception);
        }
    }

    @Override
    public void send(SimpleMailMessage simpleMessage) {
        MimeMessage mimeMessage = createMimeMessage();
        try {
            if (simpleMessage.getFrom() != null) {
                mimeMessage.setFrom(new InternetAddress(simpleMessage.getFrom()));
            }
            addRecipients(mimeMessage, Message.RecipientType.TO, simpleMessage.getTo());
            addRecipients(mimeMessage, Message.RecipientType.CC, simpleMessage.getCc());
            addRecipients(mimeMessage, Message.RecipientType.BCC, simpleMessage.getBcc());
            if (simpleMessage.getReplyTo() != null) {
                mimeMessage.setReplyTo(new Address[] {new InternetAddress(simpleMessage.getReplyTo())});
            }
            mimeMessage.setSubject(simpleMessage.getSubject(), StandardCharsets.UTF_8.name());
            mimeMessage.setText(simpleMessage.getText(), StandardCharsets.UTF_8.name());
        } catch (MessagingException exception) {
            throw new MailParseException("Could not create MIME message.", exception);
        }
        send(mimeMessage);
    }

    @Override
    public void send(SimpleMailMessage... simpleMessages) {
        for (SimpleMailMessage simpleMessage : simpleMessages) {
            send(simpleMessage);
        }
    }

    @Override
    public void send(MimeMessage mimeMessage) {
        try {
            mimeMessage.saveChanges();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            mimeMessage.writeTo(output);
            String rawMessage = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(output.toByteArray());
            restClient.post()
                    .uri(SEND_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", "Bearer " + getAccessToken())
                    .body(Map.of("raw", rawMessage))
                    .retrieve()
                    .toBodilessEntity();
        } catch (MessagingException | IOException exception) {
            throw new MailSendException("Could not encode the email message for Gmail API.", exception);
        } catch (RestClientResponseException exception) {
            throw new MailSendException(
                    "Gmail API returned HTTP " + exception.getStatusCode().value() + ".", exception);
        } catch (RestClientException exception) {
            throw new MailSendException("Could not send email using Gmail API.", exception);
        }
    }

    @Override
    public void send(MimeMessage... mimeMessages) {
        for (MimeMessage mimeMessage : mimeMessages) {
            send(mimeMessage);
        }
    }

    private String getAccessToken() {
        AccessToken current = accessToken;
        if (current != null && current.expiresAt().isAfter(Instant.now().plusSeconds(60))) {
            return current.value();
        }
        synchronized (this) {
            current = accessToken;
            if (current != null && current.expiresAt().isAfter(Instant.now().plusSeconds(60))) {
                return current.value();
            }
            return refreshAccessToken();
        }
    }

    private String refreshAccessToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("refresh_token", refreshToken);
        form.add("grant_type", "refresh_token");
        try {
            JsonNode response = restClient.post()
                    .uri(TOKEN_URL)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);
            if (response == null || !response.hasNonNull("access_token")) {
                throw new MailSendException("Google OAuth response did not contain an access token.");
            }
            long expiresIn = response.path("expires_in").asLong(3600);
            String value = response.path("access_token").asString();
            accessToken = new AccessToken(value, Instant.now().plusSeconds(expiresIn));
            return value;
        } catch (RestClientResponseException exception) {
            throw new MailSendException(
                    "Google OAuth token request returned HTTP " + exception.getStatusCode().value() + ".", exception);
        } catch (RestClientException exception) {
            throw new MailSendException("Could not obtain an access token from Google OAuth.", exception);
        }
    }

    private static void addRecipients(MimeMessage message, Message.RecipientType type, String[] recipients)
            throws MessagingException {
        if (recipients != null && recipients.length > 0) {
            message.setRecipients(type, InternetAddress.parse(String.join(",", recipients)));
        }
    }

    private static String requireConfigured(String key, String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(key + " is required when APP_MAIL_PROVIDER=gmail-api.");
        }
        return value;
    }

    private record AccessToken(String value, Instant expiresAt) { }
}
