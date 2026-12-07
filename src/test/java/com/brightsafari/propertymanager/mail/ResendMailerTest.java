package com.brightsafari.propertymanager.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The request Resend receives, and how its refusals become messages for the landlord. No network. */
class ResendMailerTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final ResendMailer mailer = new ResendMailer(builder, "re_test_key", "noreply@propertymanager.co.tz");

    private final Mail mail = new Mail("Alice Mwakyusa via Property Manager", "tenant@example.test",
            "alice@example.test", "Rent reminder – Sinza", "Hello", "<p>Hello</p>");

    @Test
    void postsTheEmailWithTheNoReplySenderAndTheLandlordAsReplyTo() {
        server.expect(requestTo("https://api.resend.com/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer re_test_key"))
                .andExpect(jsonPath("$.from").value("\"Alice Mwakyusa via Property Manager\" <noreply@propertymanager.co.tz>"))
                .andExpect(jsonPath("$.to[0]").value("tenant@example.test"))
                .andExpect(jsonPath("$.reply_to").value("alice@example.test"))
                .andExpect(jsonPath("$.subject").value("Rent reminder – Sinza"))
                .andExpect(jsonPath("$.text").value("Hello"))
                .andExpect(jsonPath("$.html").value("<p>Hello</p>"))
                .andRespond(withSuccess("{\"id\":\"abc\"}", MediaType.APPLICATION_JSON));
        mailer.send(mail);
        server.verify();
    }

    @Test
    void refusalsBecomeReasonsTheLandlordCanAct() {
        assertReason(HttpStatus.UNAUTHORIZED, "mail.error.key");
        assertReason(HttpStatus.FORBIDDEN, "mail.error.domain");
        assertReason(HttpStatus.TOO_MANY_REQUESTS, "mail.error.quota");
        assertReason(HttpStatus.UNPROCESSABLE_ENTITY, "mail.error.failed");
    }

    private void assertReason(HttpStatus status, String key) {
        server.reset();
        server.expect(requestTo("https://api.resend.com/emails")).andRespond(withStatus(status));
        assertThatThrownBy(() -> mailer.send(mail))
                .isInstanceOf(MailFailedException.class)
                .extracting(e -> ((MailFailedException) e).getReasonKey()).isEqualTo(key);
    }

    @Test
    void namesCannotBreakTheFromHeader() {
        assertThat(ResendMailer.displayName("Eve <evil@x.com>\r\nBcc: a@b.c")).isEqualTo("\"Eve evil@x.com Bcc: a@b.c\"");
        assertThat(ResendMailer.displayName("  ")).isEqualTo("Property Manager");
    }
}
