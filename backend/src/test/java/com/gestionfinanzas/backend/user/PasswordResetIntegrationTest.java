package com.gestionfinanzas.backend.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.gestionfinanzas.backend.mail.EmailSender;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {
        "app.security.jwt-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.frontend-url=https://app.example.com/"
})
@AutoConfigureMockMvc
class PasswordResetIntegrationTest {

    private static final Pattern TOKEN = Pattern.compile("https://app\\.example\\.com/#reset=([A-Za-z0-9_-]+)");

    @MockitoBean
    private EmailSender emailSender;

    @Autowired
    private PasswordResetService service;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordResetTokenRepository tokens;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private MockMvc mockMvc;

    private String email;

    @BeforeEach
    void setUp() {
        when(emailSender.send(anyString(), anyString(), anyString(), anyString(), anyString())).thenReturn(true);
        email = "reset-" + UUID.randomUUID() + "@example.com";
        users.save(new User("Ana", email, passwordEncoder.encode("old-password")));
    }

    @Test
    void emailedLinkChangesThePasswordOnce() {
        service.requestReset("  " + email.toUpperCase() + " ");
        String token = tokenFromEmail();

        service.resetPassword(token, "new-password");

        assertThat(authService.login(new AuthDtos.LoginRequest(email, "new-password")).email()).isEqualTo(email);
        assertThatThrownBy(() -> authService.login(new AuthDtos.LoginRequest(email, "old-password")))
                .isInstanceOf(InvalidCredentialsException.class);
        assertThatThrownBy(() -> service.resetPassword(token, "another-password"))
                .isInstanceOf(InvalidPasswordResetTokenException.class);
    }

    @Test
    void storesOnlyTheTokenHash() {
        service.requestReset(email);
        String token = tokenFromEmail();

        assertThat(tokens.findByTokenHash(token)).isEmpty();
        assertThat(tokens.findByTokenHash(PasswordResetService.hash(token))).isPresent();
    }

    @Test
    void unknownEmailSendsNothing() {
        service.requestReset("nobody-" + UUID.randomUUID() + "@example.com");

        verify(emailSender, after(300).never())
                .send(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void secondRequestWithinCooldownSendsNoSecondEmail() {
        service.requestReset(email);
        service.requestReset(email);

        verify(emailSender, after(500).times(1))
                .send(eq(email), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void expiredOrUnknownTokensAreRejected() {
        UUID userId = users.findByEmailIgnoreCase(email).orElseThrow().getId();
        Instant past = Instant.now().minusSeconds(3600);
        tokens.save(new PasswordResetToken(userId, PasswordResetService.hash("expired-token"),
                past.minusSeconds(60), past));

        assertThatThrownBy(() -> service.resetPassword("expired-token", "new-password"))
                .isInstanceOf(InvalidPasswordResetTokenException.class);
        assertThatThrownBy(() -> service.resetPassword("made-up-token", "new-password"))
                .isInstanceOf(InvalidPasswordResetTokenException.class);
    }

    @Test
    void endpointsWorkWithoutSessionAndHideUnknownAccounts() throws Exception {
        MvcResult csrf = mockMvc.perform(get("/api/v1/auth/csrf")).andReturn();
        Cookie csrfCookie = csrf.getResponse().getCookie("XSRF-TOKEN");
        Matcher csrfToken = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(csrf.getResponse().getContentAsString());
        assertThat(csrfToken.find()).isTrue();

        mockMvc.perform(post("/api/v1/auth/password/forgot")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfToken.group(1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody-" + UUID.randomUUID() + "@example.com\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/auth/password/reset")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfToken.group(1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"made-up\",\"password\":\"new-password\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El enlace no es válido o ha caducado. Solicita uno nuevo."));
        verify(emailSender, never()).send(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    private String tokenFromEmail() {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(emailSender, timeout(2000))
                .send(eq(email), eq("Ana"), eq("Restablece tu contraseña"), text.capture(), anyString());
        Matcher matcher = TOKEN.matcher(text.getValue());
        assertThat(matcher.find()).as("el correo contiene el enlace").isTrue();
        return matcher.group(1);
    }
}
