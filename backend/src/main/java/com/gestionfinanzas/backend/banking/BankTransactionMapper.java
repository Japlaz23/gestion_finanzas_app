package com.gestionfinanzas.backend.banking;

import com.gestionfinanzas.backend.transaction.TransactionType;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import tools.jackson.databind.JsonNode;

/**
 * Convierte los movimientos que devuelve Enable Banking en datos que la app puede guardar.
 *
 * <p>Una instancia se usa para una única consulta de movimientos de una cuenta: lleva la cuenta de
 * movimientos idénticos sin identificador del banco para darles a cada uno un id distinto y estable.
 */
final class BankTransactionMapper {

    static final int MAX_DESCRIPTION_LENGTH = 255;
    private static final int MAX_EXTERNAL_ID_LENGTH = 255;
    /** Mediodía UTC: evita que el movimiento caiga en el día anterior o siguiente según la zona horaria. */
    private static final LocalTime BOOKING_TIME = LocalTime.NOON;

    private final Map<String, Integer> occurrences = new HashMap<>();

    record BankMovement(
            String externalId,
            TransactionType type,
            BigDecimal amount,
            String description,
            Instant occurredAt) {
    }

    /** Id estable del movimiento: el del banco o, si no lo hay, una huella de sus datos. */
    String externalId(JsonNode transaction) {
        String id = text(transaction, "transaction_id");
        if (id.isBlank()) {
            id = text(transaction, "entry_reference");
        }
        if (id.isBlank()) {
            JsonNode amount = transaction.path("transaction_amount");
            String fingerprint = String.join("|",
                    date(transaction),
                    text(amount, "amount"),
                    text(amount, "currency"),
                    text(transaction, "credit_debit_indicator"),
                    description(transaction));
            String hash = sha256(fingerprint);
            int occurrence = occurrences.merge(hash, 1, Integer::sum);
            id = "h:" + hash + ":" + occurrence;
        }
        return id.length() > MAX_EXTERNAL_ID_LENGTH ? id.substring(0, MAX_EXTERNAL_ID_LENGTH) : id;
    }

    /**
     * Movimiento listo para importar, o vacío si no debe importarse (pendiente, anulado, sin fecha o
     * sin importe válido).
     */
    Optional<BankMovement> toMovement(JsonNode transaction) {
        String externalId = externalId(transaction);
        String status = text(transaction, "status");
        if (!status.isBlank() && !"BOOK".equalsIgnoreCase(status)) {
            return Optional.empty();
        }
        LocalDate bookingDate = parseDate(date(transaction));
        if (bookingDate == null) {
            return Optional.empty();
        }
        JsonNode amountNode = transaction.path("transaction_amount");
        BigDecimal amount;
        try {
            amount = new BigDecimal(text(amountNode, "amount").trim());
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
        if (amount.signum() == 0) {
            return Optional.empty();
        }
        String indicator = text(transaction, "credit_debit_indicator");
        TransactionType type;
        if ("CRDT".equalsIgnoreCase(indicator)) {
            type = TransactionType.INCOME;
        } else if ("DBIT".equalsIgnoreCase(indicator)) {
            type = TransactionType.EXPENSE;
        } else {
            type = amount.signum() > 0 ? TransactionType.INCOME : TransactionType.EXPENSE;
        }
        String description = description(transaction);
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            description = description.substring(0, MAX_DESCRIPTION_LENGTH);
        }
        return Optional.of(new BankMovement(
                externalId,
                type,
                amount.abs(),
                description.isBlank() ? null : description,
                bookingDate.atTime(BOOKING_TIME).toInstant(ZoneOffset.UTC)));
    }

    static String description(JsonNode transaction) {
        String description = text(transaction, "note");
        if (description.isBlank()) {
            JsonNode remittance = transaction.path("remittance_information");
            if (remittance.isArray()) {
                List<String> parts = new ArrayList<>();
                for (JsonNode part : remittance) {
                    if (!part.asText().isBlank()) {
                        parts.add(part.asText().trim());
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
        return description.trim();
    }

    static String date(JsonNode transaction) {
        String date = text(transaction, "booking_date");
        if (date.isBlank()) {
            date = text(transaction, "transaction_date");
        }
        if (date.isBlank()) {
            date = text(transaction, "value_date");
        }
        return date;
    }

    private static LocalDate parseDate(String value) {
        if (value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.length() > 10 ? value.substring(0, 10) : value);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        return node.path(field).asText("");
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 16);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 no está disponible", exception);
        }
    }
}
