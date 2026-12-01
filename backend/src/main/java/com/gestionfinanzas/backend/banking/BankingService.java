package com.gestionfinanzas.backend.banking;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
public class BankingService {

    private static final long AUTHORIZATION_LIFETIME_SECONDS = 600;
    private static final long CONSENT_LIFETIME_DAYS = 90;
    private static final int MAX_TRANSACTION_PAGES = 10;
    private final EnableBankingClient client;
    private final EnableBankingProperties properties;
    private final BankDataEncryptionService encryptionService;
    private final BankAuthorizationRequestRepository authorizationRepository;
    private final BankConnectionRepository connectionRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    public BankingService(
            EnableBankingClient client,
            EnableBankingProperties properties,
            BankDataEncryptionService encryptionService,
            BankAuthorizationRequestRepository authorizationRepository,
            BankConnectionRepository connectionRepository) {
        this.client = client;
        this.properties = properties;
        this.encryptionService = encryptionService;
        this.authorizationRepository = authorizationRepository;
        this.connectionRepository = connectionRepository;
    }

    public List<BankingDtos.AspspResponse> listAspsps(String country) {
        JsonNode response = client.listAspsps(country);
        JsonNode aspsps = response.path("aspsps");
        if (!aspsps.isArray()) {
            throw new BankingProviderException("Enable Banking devolvió una lista de entidades no válida", null);
        }
        List<BankingDtos.AspspResponse> result = new ArrayList<>();
        for (JsonNode aspsp : aspsps) {
            String name = text(aspsp, "name");
            String countryCode = text(aspsp, "country");
            if (!name.isBlank() && !countryCode.isBlank()) {
                result.add(new BankingDtos.AspspResponse(name, countryCode));
            }
        }
        return result;
    }

    public BankingDtos.AuthorizationResponse startAuthorization(
            UUID userId, BankingDtos.AuthorizationRequest request) {
        encryptionService.verifyKeyConfigured();
        if (properties.redirectUrl().isBlank()) {
            throw new BankingConfigurationException("Configura ENABLE_BANKING_REDIRECT_URL en el backend");
        }
        authorizationRepository.deleteByExpiresAtBefore(Instant.now());
        String state = newState();
        authorizationRepository.save(new BankAuthorizationRequest(
                state,
                userId,
                request.aspspName(),
                request.country(),
                Instant.now().plusSeconds(AUTHORIZATION_LIFETIME_SECONDS)));
        try {
            JsonNode response = client.startAuthorization(
                    request.aspspName(),
                    request.country(),
                    state,
                    properties.redirectUrl(),
                    Instant.now().plusSeconds(CONSENT_LIFETIME_DAYS * 24 * 60 * 60));
            String url = text(response, "url");
            if (url.isBlank()) {
                throw new BankingProviderException(
                        "Enable Banking no devolvió el enlace de autorización", null);
            }
            URI authorizationUri;
            try {
                authorizationUri = URI.create(url);
            } catch (IllegalArgumentException exception) {
                throw new BankingProviderException(
                        "Enable Banking devolvió un enlace de autorización no válido", exception);
            }
            if (!"https".equalsIgnoreCase(authorizationUri.getScheme())
                    || !"auth.enablebanking.com".equalsIgnoreCase(authorizationUri.getHost())
                    || authorizationUri.getUserInfo() != null
                    || authorizationUri.getPort() != -1) {
                throw new BankingProviderException(
                        "Enable Banking devolvió un enlace de autorización no válido", null);
            }
            return new BankingDtos.AuthorizationResponse(url);
        } catch (BankingException exception) {
            authorizationRepository.deleteById(state);
            throw exception;
        }
    }

    public void cancelAuthorization(String state) {
        if (state != null && !state.isBlank()) {
            authorizationRepository.deleteById(state);
        }
    }

    public void completeAuthorization(String state, String code) {
        if (state == null || state.isBlank() || code == null || code.isBlank()) {
            throw new BankAuthorizationException("La respuesta de autorización bancaria no es válida");
        }
        BankAuthorizationRequest authorization = authorizationRepository.findById(state)
                .orElseThrow(() -> new BankAuthorizationException(
                        "La solicitud de autorización ha caducado o ya se ha utilizado"));
        if (authorization.getExpiresAt().isBefore(Instant.now())) {
            authorizationRepository.delete(authorization);
            throw new BankAuthorizationException("La solicitud de autorización ha caducado");
        }
        if (authorizationRepository.consumeActive(state, Instant.now()) != 1) {
            throw new BankAuthorizationException(
                    "La solicitud de autorización ha caducado o ya se ha utilizado");
        }

        JsonNode response;
        try {
            response = client.authorizeSession(code);
        } catch (BankingException exception) {
            throw exception;
        }

        String sessionId = text(response, "session_id");
        Instant accessValidUntil = parseInstant(response.path("access").path("valid_until").asText(""));
        if (sessionId.isBlank() || accessValidUntil == null) {
            throw new BankingProviderException(
                    "Enable Banking devolvió una sesión incompleta", null);
        }
        UUID connectionId = UUID.randomUUID();
        connectionRepository.save(new BankConnection(
                connectionId,
                authorization.getUserId(),
                authorization.getAspspName(),
                authorization.getCountry(),
                encryptionService.encrypt(sessionId, encryptionContext(authorization.getUserId(), connectionId)),
                accessValidUntil));
    }

    public List<BankingDtos.ConnectionResponse> listConnections(UUID userId) {
        List<BankingDtos.ConnectionResponse> connections = new ArrayList<>();
        for (BankConnection connection : connectionRepository.findByUserIdOrderByCreatedAtDesc(userId)) {
            String sessionId = decryptSession(connection);
            JsonNode session = client.getSession(sessionId);
            List<BankingDtos.AccountResponse> accounts = new ArrayList<>();
            for (String accountUid : accountUids(session)) {
                JsonNode details = client.getAccountDetails(accountUid);
                JsonNode balanceResponse = client.getAccountBalances(accountUid);
                accounts.add(toAccount(accountUid, connection.getAspspName(), details, balanceResponse));
            }
            connections.add(new BankingDtos.ConnectionResponse(
                    connection.getId().toString(),
                    connection.getAspspName(),
                    connection.getCountry(),
                    connection.getAccessValidUntil(),
                    accounts));
        }
        return connections;
    }

    public List<BankingDtos.TransactionResponse> listTransactions(
            UUID userId, UUID connectionId, String accountUid, LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("La fecha inicial debe ser anterior o igual a la fecha final");
        }
        BankConnection connection = findConnection(userId, connectionId);
        String sessionId = decryptSession(connection);
        if (!accountUids(client.getSession(sessionId)).contains(accountUid)) {
            throw new BankConnectionNotFoundException();
        }
        List<BankingDtos.TransactionResponse> result = new ArrayList<>();
        int index = 0;
        String continuationKey = null;
        for (int page = 0; page < MAX_TRANSACTION_PAGES; page++) {
            JsonNode response = client.getAccountTransactions(accountUid, from, to, continuationKey);
            JsonNode transactions = response.path("transactions");
            if (!transactions.isArray()) {
                throw new BankingProviderException("Enable Banking devolvió movimientos no válidos", null);
            }
            for (JsonNode transaction : transactions) {
                result.add(toTransaction(transaction, index++));
            }
            continuationKey = text(response, "continuation_key");
            if (continuationKey.isBlank()) {
                return result;
            }
        }
        throw new BankingProviderException(
                "La consulta supera el límite de páginas de movimientos; reduce el intervalo de fechas", null);
    }

    public void disconnect(UUID userId, UUID connectionId) {
        BankConnection connection = findConnection(userId, connectionId);
        client.deleteSession(decryptSession(connection));
        connectionRepository.delete(connection);
    }

    private BankConnection findConnection(UUID userId, UUID connectionId) {
        return connectionRepository.findByIdAndUserId(connectionId, userId)
                .orElseThrow(BankConnectionNotFoundException::new);
    }

    private String decryptSession(BankConnection connection) {
        return encryptionService.decrypt(
                connection.getSessionCiphertext(),
                encryptionContext(connection.getUserId(), connection.getId()));
    }

    private String encryptionContext(UUID userId, UUID connectionId) {
        return userId + ":" + connectionId;
    }

    private List<String> accountUids(JsonNode session) {
        JsonNode accounts = session.path("accounts");
        if (!accounts.isArray()) {
            throw new BankingProviderException("Enable Banking devolvió cuentas no válidas", null);
        }
        List<String> accountUids = new ArrayList<>();
        for (JsonNode account : accounts) {
            String uid = account.isTextual() ? account.asText() : text(account, "uid");
            if (!uid.isBlank()) {
                accountUids.add(uid);
            }
        }
        return accountUids;
    }

    private BankingDtos.AccountResponse toAccount(
            String uid, String bankName, JsonNode details, JsonNode balanceResponse) {
        String accountName = text(details, "name");
        if (accountName.isBlank()) {
            accountName = text(details, "product");
        }
        if (accountName.isBlank()) {
            accountName = bankName;
        }
        JsonNode balanceNodes = balanceResponse.path("balances");
        if (!balanceNodes.isArray()) {
            throw new BankingProviderException("Enable Banking devolvió saldos no válidos", null);
        }
        List<BankingDtos.BalanceResponse> balances = new ArrayList<>();
        for (JsonNode balance : balanceNodes) {
            JsonNode amount = balance.path("balance_amount");
            balances.add(new BankingDtos.BalanceResponse(
                    text(balance, "name"),
                    text(amount, "amount"),
                    text(amount, "currency"),
                    text(balance, "balance_type"),
                    nullableText(balance, "reference_date")));
        }
        return new BankingDtos.AccountResponse(
                uid,
                accountName,
                text(details, "currency"),
                maskedAccountId(details),
                balances);
    }

    private BankingDtos.TransactionResponse toTransaction(JsonNode transaction, int index) {
        JsonNode amount = transaction.path("transaction_amount");
        String description = text(transaction, "note");
        if (description.isBlank()) {
            JsonNode remittance = transaction.path("remittance_information");
            if (remittance.isArray()) {
                List<String> parts = new ArrayList<>();
                for (JsonNode part : remittance) {
                    if (!part.asText().isBlank()) {
                        parts.add(part.asText());
                    }
                }
                description = String.join(" · ", parts);
            }
        }
        if (description.isBlank()) {
            description = text(transaction.path("creditor"), "name");
        }
        if (description.isBlank()) {
            description = text(transaction.path("debtor"), "name");
        }
        String id = text(transaction, "transaction_id");
        if (id.isBlank()) {
            id = text(transaction, "entry_reference");
        }
        if (id.isBlank()) {
            id = text(transaction, "booking_date") + "-" + text(amount, "amount") + "-" + index;
        }
        String date = text(transaction, "booking_date");
        if (date.isBlank()) {
            date = text(transaction, "transaction_date");
        }
        return new BankingDtos.TransactionResponse(
                id,
                text(amount, "amount"),
                text(amount, "currency"),
                text(transaction, "credit_debit_indicator"),
                description,
                date,
                text(transaction, "status"));
    }

    private String maskedAccountId(JsonNode details) {
        String accountId = text(details.path("account_id"), "iban");
        if (accountId.isBlank()) {
            JsonNode otherIds = details.path("all_account_ids");
            if (otherIds.isArray() && !otherIds.isEmpty()) {
                accountId = text(otherIds.get(0), "identification");
            }
        }
        String compact = accountId.replaceAll("\\s", "");
        return compact.isBlank() ? "" : "****" + compact.substring(Math.max(0, compact.length() - 4));
    }

    private String newState() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private Instant parseInstant(String value) {
        if (value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (java.time.format.DateTimeParseException exception) {
            return null;
        }
    }

    private String text(JsonNode node, String field) {
        return node.path(field).asText("");
    }

    private String nullableText(JsonNode node, String field) {
        String value = text(node, field);
        return value.isBlank() ? null : value;
    }
}
