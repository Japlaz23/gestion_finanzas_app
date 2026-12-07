package com.gestionfinanzas.backend.banking;

import java.math.BigDecimal;
import java.net.URI;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import com.gestionfinanzas.backend.transaction.FinancialTransaction;
import com.gestionfinanzas.backend.transaction.TransactionRepository;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
public class BankingService {

    private static final long AUTHORIZATION_LIFETIME_SECONDS = 600;
    private static final Logger log = LoggerFactory.getLogger(BankingService.class);
    private static final long CONSENT_LIFETIME_DAYS = 90;
    /** Margen para que el consentimiento pedido no supere el máximo del banco por segundos. */
    private static final long CONSENT_MARGIN_SECONDS = 3600;
    private static final int MAX_TRANSACTION_PAGES = 10;
    private static final int MAX_SYNC_PAGES = 50;
    static final int SYNC_DAYS = 90;
    static final String IMPORTED_CATEGORY = "Otros";
    private final EnableBankingClient client;
    private final EnableBankingProperties properties;
    private final BankDataEncryptionService encryptionService;
    private final BankAuthorizationRequestRepository authorizationRepository;
    private final BankConnectionRepository connectionRepository;
    private final TransactionRepository transactionRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    public BankingService(
            EnableBankingClient client,
            EnableBankingProperties properties,
            BankDataEncryptionService encryptionService,
            BankAuthorizationRequestRepository authorizationRepository,
            BankConnectionRepository connectionRepository,
            TransactionRepository transactionRepository) {
        this.client = client;
        this.properties = properties;
        this.encryptionService = encryptionService;
        this.authorizationRepository = authorizationRepository;
        this.connectionRepository = connectionRepository;
        this.transactionRepository = transactionRepository;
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
                    Instant.now().plusSeconds(consentSeconds(request.aspspName(), request.country())));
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
            if (!isEnableBankingUrl(authorizationUri)) {
                log.warn("Enlace de autorización rechazado: esquema {}, host {}",
                        authorizationUri.getScheme(), authorizationUri.getHost());
                throw new BankingProviderException(
                        "Enable Banking devolvió un enlace de autorización no válido", null);
            }
            return new BankingDtos.AuthorizationResponse(url);
        } catch (BankingException exception) {
            authorizationRepository.deleteById(state);
            throw exception;
        }
    }

    /** Solo HTTPS a enablebanking.com o sus subdominios, sin usuario ni puerto: evita redirecciones abiertas. */
    static boolean isEnableBankingUrl(URI uri) {
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(java.util.Locale.ROOT);
        return "https".equalsIgnoreCase(uri.getScheme())
                && (host.equals("enablebanking.com") || host.endsWith(".enablebanking.com"))
                && uri.getUserInfo() == null
                && uri.getPort() == -1;
    }

    /**
     * Duración del consentimiento: {@value #CONSENT_LIFETIME_DAYS} días o el máximo que admita el banco
     * ({@code maximum_consent_validity}, en segundos), lo que sea menor.
     */
    private long consentSeconds(String aspspName, String country) {
        long wanted = CONSENT_LIFETIME_DAYS * 24 * 60 * 60;
        try {
            for (JsonNode aspsp : client.listAspsps(country).path("aspsps")) {
                if (aspspName.equals(text(aspsp, "name"))) {
                    return consentSeconds(wanted, aspsp.path("maximum_consent_validity").asLong(0));
                }
            }
        } catch (BankingException exception) {
            log.warn("No se pudo consultar la validez máxima del consentimiento de {}: {}",
                    aspspName, exception.getMessage());
        }
        return wanted;
    }

    static long consentSeconds(long wanted, long maximum) {
        if (maximum <= 0) {
            return wanted;
        }
        long allowed = maximum > 2 * CONSENT_MARGIN_SECONDS ? maximum - CONSENT_MARGIN_SECONDS : maximum;
        return Math.min(wanted, allowed);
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
                    connection.getLastSyncedAt(),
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
        BankTransactionMapper mapper = new BankTransactionMapper();
        List<BankingDtos.TransactionResponse> result = new ArrayList<>();
        for (JsonNode transaction : fetchTransactions(accountUid, from, to, MAX_TRANSACTION_PAGES)) {
            result.add(toTransaction(transaction, mapper));
        }
        return result;
    }

    /**
     * Importa como movimientos de origen BANK los movimientos contabilizados de los últimos
     * {@value #SYNC_DAYS} días de todas las cuentas de la conexión. Los ya importados se omiten.
     */
    public BankingDtos.SyncResponse sync(UUID userId, UUID connectionId) {
        BankConnection connection = findConnection(userId, connectionId);
        String sessionId = decryptSession(connection);
        List<String> accountUids = accountUids(client.getSession(sessionId));
        LocalDate to = LocalDate.now(ZoneOffset.UTC);
        LocalDate from = to.minusDays(SYNC_DAYS);

        int imported = 0;
        int alreadyImported = 0;
        int ignored = 0;
        for (String accountUid : accountUids) {
            BankTransactionMapper mapper = new BankTransactionMapper();
            Map<String, BankTransactionMapper.BankMovement> movements = new LinkedHashMap<>();
            for (JsonNode transaction : fetchTransactions(accountUid, from, to, MAX_SYNC_PAGES)) {
                Optional<BankTransactionMapper.BankMovement> movement = mapper.toMovement(transaction);
                if (movement.isEmpty()) {
                    ignored++;
                } else if (movements.putIfAbsent(movement.get().externalId(), movement.get()) != null) {
                    alreadyImported++;
                }
            }
            if (movements.isEmpty()) {
                continue;
            }
            Set<String> existing = transactionRepository.findExistingExternalIds(
                    userId, accountUid, movements.keySet());
            List<FinancialTransaction> toSave = new ArrayList<>();
            for (BankTransactionMapper.BankMovement movement : movements.values()) {
                if (existing.contains(movement.externalId())) {
                    alreadyImported++;
                    continue;
                }
                toSave.add(FinancialTransaction.fromBank(
                        userId,
                        movement.type(),
                        movement.amount(),
                        IMPORTED_CATEGORY,
                        movement.description(),
                        movement.occurredAt(),
                        connection.getId(),
                        accountUid,
                        movement.externalId()));
            }
            transactionRepository.saveAll(toSave);
            imported += toSave.size();
        }

        Instant syncedAt = Instant.now();
        connection.markSynced(syncedAt, totalBalance(accountUids));
        connectionRepository.save(connection);
        return new BankingDtos.SyncResponse(imported, alreadyImported, ignored, accountUids.size(), syncedAt);
    }

    /** Suma del saldo de cada cuenta, o null si no se pudo leer el de alguna. */
    private BigDecimal totalBalance(List<String> accountUids) {
        BigDecimal total = BigDecimal.ZERO;
        for (String accountUid : accountUids) {
            BigDecimal balance;
            try {
                balance = preferredBalance(client.getAccountBalances(accountUid));
            } catch (BankingException exception) {
                return null;
            }
            if (balance == null) {
                return null;
            }
            total = total.add(balance);
        }
        return total;
    }

    /** Saldo contable si existe; si no, el disponible o el primero que devuelva el banco. */
    static BigDecimal preferredBalance(JsonNode balanceResponse) {
        if (balanceResponse == null || !balanceResponse.path("balances").isArray()) {
            return null;
        }
        JsonNode chosen = null;
        int chosenRank = Integer.MAX_VALUE;
        List<String> preference = List.of("CLBD", "ITBD", "XPCD", "CLAV", "ITAV", "OPBD");
        for (JsonNode balance : balanceResponse.path("balances")) {
            int rank = preference.indexOf(balance.path("balance_type").asText(""));
            rank = rank < 0 ? preference.size() : rank;
            if (rank < chosenRank) {
                chosen = balance;
                chosenRank = rank;
            }
        }
        if (chosen == null) {
            return null;
        }
        try {
            return new BigDecimal(chosen.path("balance_amount").path("amount").asText("").trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private List<JsonNode> fetchTransactions(String accountUid, LocalDate from, LocalDate to, int maxPages) {
        List<JsonNode> result = new ArrayList<>();
        String continuationKey = null;
        for (int page = 0; page < maxPages; page++) {
            JsonNode response = client.getAccountTransactions(accountUid, from, to, continuationKey);
            JsonNode transactions = response.path("transactions");
            if (!transactions.isArray()) {
                throw new BankingProviderException("Enable Banking devolvió movimientos no válidos", null);
            }
            for (JsonNode transaction : transactions) {
                result.add(transaction);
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

    private BankingDtos.TransactionResponse toTransaction(JsonNode transaction, BankTransactionMapper mapper) {
        JsonNode amount = transaction.path("transaction_amount");
        return new BankingDtos.TransactionResponse(
                mapper.externalId(transaction),
                text(amount, "amount"),
                text(amount, "currency"),
                text(transaction, "credit_debit_indicator"),
                BankTransactionMapper.description(transaction),
                BankTransactionMapper.date(transaction),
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
