package com.gestionfinanzas.backend.mail;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Envío con la API HTTP de Brevo (puerto 443). Render gratuito bloquea los puertos SMTP, así que no
 * se usa SMTP.
 */
@Component
public class BrevoEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(BrevoEmailSender.class);
    private static final String API_URL = "https://api.brevo.com/v3/smtp/email";

    private final RestClient restClient;
    private final String apiKey;
    private final String fromEmail;
    private final String fromName;

    public BrevoEmailSender(
            @Value("${app.mail.brevo-api-key:}") String apiKey,
            @Value("${app.mail.from-email:}") String fromEmail,
            @Value("${app.mail.from-name:números}") String fromName) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(15));
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
        this.apiKey = apiKey.trim();
        this.fromEmail = fromEmail.trim();
        this.fromName = fromName.trim();
    }

    @Override
    public boolean isConfigured() {
        return !apiKey.isEmpty() && !fromEmail.isEmpty();
    }

    @Override
    public boolean send(String toEmail, String toName, String subject, String textContent, String htmlContent) {
        if (!isConfigured()) {
            log.warn("Correo no configurado (BREVO_API_KEY / MAIL_FROM_EMAIL): no se envía \"{}\"", subject);
            return false;
        }
        Map<String, Object> body = Map.of(
                "sender", Map.of("name", fromName, "email", fromEmail),
                "to", List.of(Map.of("email", toEmail, "name", toName)),
                "subject", subject,
                // Brevo admite un único tipo de contenido por petición; se envía la versión HTML.
                "htmlContent", htmlContent);
        try {
            restClient.post()
                    .uri(API_URL)
                    .header("api-key", apiKey)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (RestClientResponseException exception) {
            log.warn("Brevo rechazó el correo: HTTP {} {}", exception.getStatusCode().value(),
                    exception.getResponseBodyAsString());
            throw new EmailDeliveryException("No se pudo enviar el correo", exception);
        } catch (RestClientException exception) {
            log.warn("No se pudo contactar con Brevo: {}", exception.getMessage());
            throw new EmailDeliveryException("No se pudo enviar el correo", exception);
        }
    }
}
