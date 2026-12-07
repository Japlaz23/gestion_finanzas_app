package com.gestionfinanzas.backend.user;

import com.gestionfinanzas.backend.mail.EmailSender;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

/**
 * Recuperación de contraseña por correo con enlaces de un solo uso.
 *
 * <p>La respuesta a quien pide el enlace es siempre la misma, exista o no la cuenta, y el correo se
 * envía en segundo plano para que el tiempo de respuesta tampoco lo delate.
 */
@Service
public class PasswordResetService {

    static final Duration TOKEN_LIFETIME = Duration.ofMinutes(30);
    static final Duration REQUEST_COOLDOWN = Duration.ofMinutes(1);
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private final UserRepository users;
    private final PasswordResetTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final EmailSender emailSender;
    private final Executor executor;
    private final Clock clock;
    private final String frontendUrl;
    private final boolean logLinks;
    private final SecureRandom secureRandom = new SecureRandom();

    public PasswordResetService(
            UserRepository users,
            PasswordResetTokenRepository tokens,
            PasswordEncoder passwordEncoder,
            EmailSender emailSender,
            Executor applicationTaskExecutor,
            Optional<Clock> clock,
            @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl,
            @Value("${app.mail.log-reset-links:false}") boolean logLinks) {
        this.users = users;
        this.tokens = tokens;
        this.passwordEncoder = passwordEncoder;
        this.emailSender = emailSender;
        this.executor = applicationTaskExecutor;
        this.clock = clock.orElse(Clock.systemUTC());
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
        this.logLinks = logLinks;
    }

    /** Crea un enlace y lo envía por correo si la cuenta existe. No revela si existe. */
    @Transactional
    public void requestReset(String rawEmail) {
        Instant now = clock.instant();
        tokens.deleteExpired(now);
        Optional<User> found = users.findByEmailIgnoreCase(rawEmail.trim());
        if (found.isEmpty()) {
            return;
        }
        User user = found.get();
        if (tokens.existsByUserIdAndCreatedAtAfter(user.getId(), now.minus(REQUEST_COOLDOWN))) {
            return;
        }
        String token = newToken();
        tokens.save(new PasswordResetToken(user.getId(), hash(token), now, now.plus(TOKEN_LIFETIME)));
        String link = frontendUrl + "/#reset=" + token;
        executor.execute(() -> sendResetEmail(user, link));
    }

    /** Cambia la contraseña si el token es válido, no ha caducado y no se ha usado. */
    @Transactional
    public void resetPassword(String token, String newPassword) {
        Instant now = clock.instant();
        PasswordResetToken resetToken = tokens.findByTokenHash(hash(token.trim()))
                .orElseThrow(InvalidPasswordResetTokenException::new);
        if (tokens.consume(resetToken.getId(), now) != 1) {
            throw new InvalidPasswordResetTokenException();
        }
        User user = users.findById(resetToken.getUserId())
                .orElseThrow(InvalidPasswordResetTokenException::new);
        user.changePasswordHash(passwordEncoder.encode(newPassword));
        users.save(user);
        tokens.deleteOthersForUser(user.getId(), resetToken.getId());
    }

    private void sendResetEmail(User user, String link) {
        String name = user.getName();
        String text = """
                Hola %s:

                Hemos recibido una solicitud para restablecer la contraseña de tu cuenta.
                Abre este enlace para elegir una nueva (caduca en %d minutos y solo funciona una vez):

                %s

                Si no lo has pedido tú, ignora este correo: tu contraseña no cambiará.
                """.formatted(name, TOKEN_LIFETIME.toMinutes(), link);
        String safeName = HtmlUtils.htmlEscape(name, "UTF-8");
        String safeLink = HtmlUtils.htmlEscape(link, "UTF-8");
        String html = """
                <p>Hola %s:</p>
                <p>Hemos recibido una solicitud para restablecer la contraseña de tu cuenta.</p>
                <p><a href="%s" style="background:#242630;color:#fff;padding:10px 16px;border-radius:7px;\
                text-decoration:none;display:inline-block">Elegir nueva contraseña</a></p>
                <p>El enlace caduca en %d minutos y solo funciona una vez.</p>
                <p style="color:#777">Si no lo has pedido tú, ignora este correo: tu contraseña no cambiará.</p>
                """.formatted(safeName, safeLink, TOKEN_LIFETIME.toMinutes());
        try {
            boolean sent = emailSender.send(user.getEmail(), name, "Restablece tu contraseña", text, html);
            if (!sent && logLinks) {
                log.info("Enlace de recuperación (solo desarrollo, app.mail.log-reset-links=true): {}", link);
            }
        } catch (RuntimeException exception) {
            log.warn("No se pudo enviar el correo de recuperación: {}", exception.getMessage());
        }
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 no está disponible", exception);
        }
    }
}
