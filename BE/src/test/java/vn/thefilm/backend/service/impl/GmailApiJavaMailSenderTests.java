package vn.thefilm.backend.service.impl;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class GmailApiJavaMailSenderTests {
    @Test
    void refreshesOAuthTokenAndSendsMimeMessageThroughGmailApi() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://oauth2.googleapis.com/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {"access_token":"access-token","expires_in":3600,"token_type":"Bearer"}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages/send"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", startsWith("Bearer ")))
                .andExpect(jsonPath("$.raw").exists())
                .andRespond(withSuccess("{\"id\":\"message-id\"}", MediaType.APPLICATION_JSON));

        GmailApiJavaMailSender mailSender = new GmailApiJavaMailSender(
                builder.build(), "client-id", "client-secret", "refresh-token");
        var message = mailSender.createMimeMessage();
        message.setFrom("sender@gmail.com");
        message.setRecipients(jakarta.mail.Message.RecipientType.TO, "recipient@example.com");
        message.setSubject("THEFILM test");
        message.setText("Email sent by Gmail API.");

        mailSender.send(message);
        server.verify();
    }
}
