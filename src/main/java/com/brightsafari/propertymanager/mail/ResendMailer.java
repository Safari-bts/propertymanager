package com.brightsafari.propertymanager.mail;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Sends email through Resend's HTTP API (https://resend.com). HTTPS on port 443, so it works on Render's free
 * plan, where outgoing SMTP is blocked. The from address must be on a domain verified in Resend.
 */
public class ResendMailer implements Mailer {

    private static final Logger log = LoggerFactory.getLogger(ResendMailer.class);

    private final RestClient http;
    private final String fromAddress;

    public ResendMailer(RestClient.Builder builder, String apiKey, String fromAddress) {
        this.http = builder.baseUrl("https://api.resend.com")
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .build();
        this.fromAddress = fromAddress;
    }

    @Override
    public void send(Mail mail) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("from", displayName(mail.fromName()) + " <" + fromAddress + ">");
        body.put("to", List.of(mail.to()));
        if (mail.replyTo() != null) {
            body.put("reply_to", mail.replyTo());
        }
        body.put("subject", mail.subject());
        body.put("text", mail.text());
        if (mail.html() != null) {
            body.put("html", mail.html());
        }
        try {
            http.post().uri("/emails").contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity();
        } catch (RestClientResponseException e) {
            HttpStatusCode status = e.getStatusCode();
            log.warn("Resend refused the email ({}): {}", status.value(), e.getResponseBodyAsString());
            String key = switch (status.value()) {
                case 401 -> "mail.error.key";
                case 403 -> "mail.error.domain";
                case 429 -> "mail.error.quota";
                default -> "mail.error.failed";
            };
            throw new MailFailedException(key, "Resend " + status.value(), e);
        } catch (ResourceAccessException e) {
            log.warn("Resend unreachable: {}", e.getMessage());
            throw new MailFailedException("mail.error.offline", e.getMessage(), e);
        }
    }

    @Override
    public boolean isLive() { return true; }

    /** Strips characters that would break the "Name <address>" header. */
    static String displayName(String name) {
        String clean = name == null ? "" : name.replaceAll("[<>\"\\r\\n,;]", " ").replaceAll("\\s+", " ").strip();
        return clean.isEmpty() ? "Property Manager" : "\"" + clean + "\"";
    }
}
