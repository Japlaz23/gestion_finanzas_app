package com.gestionfinanzas.backend.user;

import com.gestionfinanzas.backend.config.CurrentUser;
import com.gestionfinanzas.backend.config.JwtTokenService;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService service;
    private final PasswordResetService passwordResetService;
    private final JwtTokenService tokenService;
    private final boolean cookieSecure;
    private final String cookieSameSite;

    public AuthController(
            AuthService service,
            PasswordResetService passwordResetService,
            JwtTokenService tokenService,
            @Value("${app.security.cookie-secure:false}") boolean cookieSecure,
            @Value("${app.security.cookie-same-site:Lax}") String cookieSameSite) {
        this.service = service;
        this.passwordResetService = passwordResetService;
        this.tokenService = tokenService;
        this.cookieSecure = cookieSecure;
        this.cookieSameSite = cookieSameSite;
    }

    @GetMapping("/csrf")
    public AuthDtos.CsrfResponse csrf(CsrfToken csrfToken) {
        return new AuthDtos.CsrfResponse(csrfToken.getToken());
    }

    @GetMapping("/me")
    public AuthDtos.UserResponse currentUser(@AuthenticationPrincipal Jwt jwt) {
        return service.findUser(CurrentUser.id(jwt));
    }

    @PostMapping("/register")
    public ResponseEntity<AuthDtos.UserResponse> register(
            @Valid @RequestBody AuthDtos.RegisterRequest request) {
        AuthDtos.UserResponse response = service.register(request);
        return ResponseEntity.created(URI.create("/api/v1/users/" + response.id()))
                .header(HttpHeaders.SET_COOKIE, sessionCookie(response.id()).toString())
                .body(response);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthDtos.UserResponse> login(@Valid @RequestBody AuthDtos.LoginRequest request) {
        AuthDtos.UserResponse response = service.login(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, sessionCookie(response.id()).toString())
                .body(response);
    }

    @PostMapping("/mobile/register")
    public ResponseEntity<AuthDtos.MobileSessionResponse> registerMobile(
            @Valid @RequestBody AuthDtos.RegisterRequest request) {
        AuthDtos.UserResponse user = service.register(request);
        return ResponseEntity.created(URI.create("/api/v1/users/" + user.id()))
                .body(new AuthDtos.MobileSessionResponse(user, tokenService.issue(user.id())));
    }

    @PostMapping("/mobile/login")
    public AuthDtos.MobileSessionResponse loginMobile(@Valid @RequestBody AuthDtos.LoginRequest request) {
        AuthDtos.UserResponse user = service.login(request);
        return new AuthDtos.MobileSessionResponse(user, tokenService.issue(user.id()));
    }

    /** Siempre responde 204, exista o no la cuenta, para no revelar qué correos están registrados. */
    @PostMapping("/password/forgot")
    public ResponseEntity<Void> forgotPassword(@Valid @RequestBody AuthDtos.ForgotPasswordRequest request) {
        passwordResetService.requestReset(request.email());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/password/reset")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody AuthDtos.ResetPasswordRequest request) {
        passwordResetService.resetPassword(request.token(), request.password());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        ResponseCookie expiredCookie = ResponseCookie.from("FINANCE_SESSION", "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite(cookieSameSite)
                .path("/api/v1")
                .maxAge(Duration.ZERO)
                .build();
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, expiredCookie.toString()).build();
    }

    private ResponseCookie sessionCookie(java.util.UUID userId) {
        return ResponseCookie.from("FINANCE_SESSION", tokenService.issue(userId))
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite(cookieSameSite)
                .path("/api/v1")
                .maxAge(tokenService.expiration())
                .build();
    }
}
