package vn.thefilm.backend.config;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.RestClient;
import vn.thefilm.backend.service.impl.GmailApiJavaMailSender;

@Configuration
@ConditionalOnProperty(name = "app.mail.provider", havingValue = "gmail-api")
public class GmailApiMailConfiguration {
    @Bean
    @Primary
    JavaMailSender gmailApiJavaMailSender(
            @Value("${GMAIL_API_CLIENT_ID:}") String clientId,
            @Value("${GMAIL_API_CLIENT_SECRET:}") String clientSecret,
            @Value("${GMAIL_API_REFRESH_TOKEN:}") String refreshToken) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        return new GmailApiJavaMailSender(
                RestClient.builder().requestFactory(requestFactory).build(),
                clientId, clientSecret, refreshToken);
    }
}
