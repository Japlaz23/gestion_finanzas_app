package com.gestionfinanzas.backend.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = "app.security.jwt-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
@AutoConfigureMockMvc
class SecurityIntegrationTests {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void protectedEndpointsRejectRequestsWithoutJwt() throws Exception {
        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/banking/connections"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void corsPreflightAllowsCredentialedVercelRequests() throws Exception {
        mockMvc.perform(options("/api/v1/auth/me")
                        .header(HttpHeaders.ORIGIN, "https://gestion-finanzas-app-eight.vercel.app")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        "https://gestion-finanzas-app-eight.vercel.app"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    void expiredSessionCookieDoesNotBlockLogin() throws Exception {
        Cookie staleSessionCookie = new Cookie("FINANCE_SESSION", "expired.jwt.token");
        MvcResult csrfResult = mockMvc.perform(get("/api/v1/auth/csrf")
                        .cookie(staleSessionCookie))
                .andExpect(status().isOk())
                .andReturn();
        Cookie csrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        Matcher csrfTokenMatcher = Pattern.compile("\"token\":\"([^\"]+)\"")
                .matcher(csrfResult.getResponse().getContentAsString());
        if (!csrfTokenMatcher.find()) {
            throw new AssertionError("CSRF response did not contain a token");
        }

        mockMvc.perform(post("/api/v1/auth/login")
                        .cookie(staleSessionCookie, csrfCookie)
                        .header("X-XSRF-TOKEN", csrfTokenMatcher.group(1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"missing-%s@example.com","password":"testing-password"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("WWW-Authenticate"))
                .andExpect(jsonPath("$.error").value("El correo o la contraseña no son correctos"));
    }

    @Test
    void httpOnlySessionCookieAuthorizesAndScopesApiRequests() throws Exception {
        MvcResult csrfResult = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie csrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        Matcher csrfTokenMatcher = Pattern.compile("\"token\":\"([^\"]+)\"")
                .matcher(csrfResult.getResponse().getContentAsString());
        if (!csrfTokenMatcher.find()) {
            throw new AssertionError("CSRF response did not contain a token");
        }
        String csrfToken = csrfTokenMatcher.group(1);

        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"JWT test","email":"jwt-%s@example.com","password":"testing-password"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie sessionCookie = registerResult.getResponse().getCookie("FINANCE_SESSION");

        mockMvc.perform(post("/api/v1/categories")
                        .cookie(sessionCookie, csrfCookie)
                        .header("X-XSRF-TOKEN", csrfToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Solo mi usuario\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/categories")
                        .param("userId", UUID.randomUUID().toString())
                        .cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'Solo mi usuario')]").exists());
    }
}
