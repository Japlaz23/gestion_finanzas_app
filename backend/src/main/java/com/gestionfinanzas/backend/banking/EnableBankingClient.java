package com.gestionfinanzas.backend.banking;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class EnableBankingClient {

    private static final String API_BASE_URL = "https://api.enablebanking.com";
    private static final String ISSUER = "enablebanking.com";
    private static final String AUDIENCE = "api.enablebanking.com";
    private static final Logger log = LoggerFactory.getLogger(EnableBankingClient.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Pattern SAFE_DETAIL = Pattern.compile("[^\\p{L}\\p{N} _.:,()'/-]");
    private static final int MAX_LOGGED_BODY = 2000;
    private static final int MAX_DETAIL = 160;
    private final RestClient restClient;
    private final EnableBankingProperties properties;
    private volatile RSAPrivateKey privateKey;

    public EnableBankingClient(EnableBankingProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(20));
        this.restClient = RestClient.builder()
                .baseUrl(API_BASE_URL)
                .requestFactory(requestFactory)
                .build();
        this.properties = properties;
    }

    public JsonNode listAspsps(String country) {
        return executeJson(() -> restClient.get()
                .uri(uriBuilder -> uriBuilder.path("/aspsps")
                        .queryParam("country", country)
                        .queryParam("service", "AIS")
                        .build())
                .headers(headers -> headers.setBearerAuth(createApplicationToken()))
                .retrieve()
                .body(JsonNode.class));
    }

    public JsonNode startAuthorization(String aspspName, String country, String state, String redirectUrl,
                                       Instant accessValidUntil) {
        Map<String, Object> request = Map.of(
                "access", Map.of("valid_until", accessValidUntil.toString()),
                "aspsp", Map.of("name", aspspName, "country", country),
                "state", state,
                "redirect_url", redirectUrl,
                "psu_type", "personal");
        return executeJson(() -> restClient.post()
                .uri("/auth")
                .headers(headers -> headers.setBearerAuth(createApplicationToken()))
                .body(request)
                .retrieve()
                .body(JsonNode.class));
    }

    public JsonNode authorizeSession(String code) {
        return executeJson(() -> restClient.post()
                .uri("/sessions")
                .headers(headers -> headers.setBearerAuth(createApplicationToken()))
                .body(Map.of("code", code))
                .retrieve()
                .body(JsonNode.class));
    }

    public JsonNode getSession(String sessionId) {
        return executeJson(() -> restClient.get()
                .uri("/sessions/{sessionId}", sessionId)
                .headers(headers -> headers.setBearerAuth(createApplicationToken()))
                .retrieve()
                .body(JsonNode.class));
    }

    public JsonNode getAccountDetails(String accountUid) {
        return executeJson(() -> restClient.get()
                .uri("/accounts/{accountUid}/details", accountUid)
                .headers(headers -> headers.setBearerAuth(createApplicationToken()))
                .retrieve()
                .body(JsonNode.class));
    }

    public JsonNode getAccountBalances(String accountUid) {
        return executeJson(() -> restClient.get()
                .uri("/accounts/{accountUid}/balances", accountUid)
                .headers(headers -> headers.setBearerAuth(createApplicationToken()))
                .retrieve()
                .body(JsonNode.class));
    }

    public JsonNode getAccountTransactions(
            String accountUid, LocalDate from, LocalDate to, String continuationKey) {
        return executeJson(() -> restClient.get()
                .uri(uriBuilder -> {
                    var builder = uriBuilder.path("/accounts/{accountUid}/transactions")
                            .queryParam("date_from", from)
                            .queryParam("date_to", to);
                    if (continuationKey != null && !continuationKey.isBlank()) {
                        builder.queryParam("continuation_key", continuationKey);
                    }
                    return builder.build(accountUid);
                })
                .headers(headers -> headers.setBearerAuth(createApplicationToken()))
                .retrieve()
                .body(JsonNode.class));
    }

    public void deleteSession(String sessionId) {
        execute(() -> {
            restClient.delete()
                    .uri("/sessions/{sessionId}", sessionId)
                    .headers(headers -> headers.setBearerAuth(createApplicationToken()))
                    .retrieve()
                    .toBodilessEntity();
            return null;
        });
    }

    private <T> T execute(Supplier<T> request) {
        try {
            return request.get();
        } catch (BankingException exception) {
            throw exception;
        } catch (RestClientResponseException exception) {
            String body = exception.getResponseBodyAsString();
            log.warn("Enable Banking respondió HTTP {}: {}", exception.getStatusCode().value(),
                    body.length() > MAX_LOGGED_BODY ? body.substring(0, MAX_LOGGED_BODY) + "…" : body);
            String detail = providerErrorDetail(body);
            throw new BankingProviderException(
                    "Enable Banking rechazó la solicitud (HTTP " + exception.getStatusCode().value()
                            + (detail.isEmpty() ? "" : ": " + detail) + ")",
                    exception);
        } catch (RestClientException exception) {
            log.warn("No se pudo contactar con Enable Banking: {}", exception.getMessage());
            throw new BankingProviderException(
                    "No se pudo completar la solicitud a Enable Banking", exception);
        }
    }

    private JsonNode executeJson(Supplier<JsonNode> request) {
        JsonNode response = execute(request);
        if (response == null) {
            throw new BankingProviderException("Enable Banking devolvió una respuesta vacía", null);
        }
        return response;
    }

    /**
     * Código o mensaje de error de una respuesta de Enable Banking, saneado para poder mostrarlo
     * al usuario. Vacío si el cuerpo no es JSON o no trae ninguno.
     */
    static String providerErrorDetail(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        JsonNode node;
        try {
            node = JSON.readTree(body);
        } catch (RuntimeException exception) {
            return "";
        }
        String detail = "";
        for (String field : new String[] {"error", "message", "detail"}) {
            JsonNode value = node.path(field);
            if (value.isTextual() && !value.asText().isBlank()) {
                detail = value.asText();
                break;
            }
        }
        detail = SAFE_DETAIL.matcher(detail).replaceAll(" ").replaceAll("\\s+", " ").trim();
        return detail.length() > MAX_DETAIL ? detail.substring(0, MAX_DETAIL) + "…" : detail;
    }

    String createApplicationToken() {
        if (properties.applicationId().isBlank()) {
            throw new BankingConfigurationException("Configura ENABLE_BANKING_APP_ID en el backend");
        }
        try {
            Instant now = Instant.now();
            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .type(JOSEObjectType.JWT)
                    .keyID(properties.applicationId())
                    .build();
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(ISSUER)
                    .audience(AUDIENCE)
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plusSeconds(300)))
                    .build();
            SignedJWT token = new SignedJWT(header, claims);
            token.sign(new RSASSASigner(privateKey()));
            return token.serialize();
        } catch (BankingException exception) {
            throw exception;
        } catch (JOSEException exception) {
            throw new BankingConfigurationException("No se pudo firmar la solicitud de Enable Banking", exception);
        }
    }

    private RSAPrivateKey privateKey() {
        if (privateKey != null) {
            return privateKey;
        }
        synchronized (this) {
            if (privateKey != null) {
                return privateKey;
            }
            String pem = loadPrivateKeyPem();
            boolean pkcs1 = pem.contains("-----BEGIN RSA PRIVATE KEY-----");
            String encoded = pem.replace("\\n", "\n")
                    .replaceAll("-----BEGIN (?:RSA )?PRIVATE KEY-----", "")
                    .replaceAll("-----END (?:RSA )?PRIVATE KEY-----", "")
                    .replaceAll("\\s", "");
            if (encoded.isBlank()) {
                throw new BankingConfigurationException(
                        "Configura ENABLE_BANKING_PRIVATE_KEY_PATH o ENABLE_BANKING_PRIVATE_KEY_PEM");
            }
            try {
                byte[] keyBytes = Base64.getDecoder().decode(encoded);
                if (pkcs1) {
                    keyBytes = wrapPkcs1Key(keyBytes);
                }
                privateKey = (RSAPrivateKey) KeyFactory.getInstance("RSA")
                        .generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
                return privateKey;
            } catch (java.security.GeneralSecurityException | IllegalArgumentException | ClassCastException exception) {
                throw new BankingConfigurationException(
                        "La clave privada de Enable Banking debe ser RSA sin cifrar", exception);
            }
        }
    }

    private byte[] wrapPkcs1Key(byte[] pkcs1Key) {
        byte[] algorithmIdentifier = new byte[] {
                0x30, 0x0d, 0x06, 0x09, 0x2a, (byte) 0x86, 0x48, (byte) 0x86,
                (byte) 0xf7, 0x0d, 0x01, 0x01, 0x01, 0x05, 0x00
        };
        byte[] version = new byte[] {0x02, 0x01, 0x00};
        byte[] privateKeyOctets = derElement(0x04, pkcs1Key);
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        content.writeBytes(version);
        content.writeBytes(algorithmIdentifier);
        content.writeBytes(privateKeyOctets);
        return derElement(0x30, content.toByteArray());
    }

    private byte[] derElement(int tag, byte[] value) {
        byte[] length = derLength(value.length);
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        result.write(tag);
        result.writeBytes(length);
        result.writeBytes(value);
        return result.toByteArray();
    }

    private byte[] derLength(int length) {
        if (length < 128) {
            return new byte[] {(byte) length};
        }
        int byteCount = 0;
        for (int value = length; value > 0; value >>>= 8) {
            byteCount++;
        }
        byte[] encoded = new byte[byteCount + 1];
        encoded[0] = (byte) (0x80 | byteCount);
        for (int index = byteCount; index > 0; index--) {
            encoded[index] = (byte) length;
            length >>>= 8;
        }
        return encoded;
    }

    private String loadPrivateKeyPem() {
        if (!properties.privateKeyPath().isBlank()) {
            try {
                return Files.readString(Path.of(properties.privateKeyPath()), StandardCharsets.UTF_8);
            } catch (IOException exception) {
                throw new BankingConfigurationException(
                        "No se pudo leer ENABLE_BANKING_PRIVATE_KEY_PATH", exception);
            }
        }
        return properties.privateKeyPem();
    }
}
