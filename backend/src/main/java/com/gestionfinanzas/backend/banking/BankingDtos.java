package com.gestionfinanzas.backend.banking;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public final class BankingDtos {

    private BankingDtos() {
    }

    public record AuthorizationRequest(
            @NotBlank @Size(max = 160) String aspspName,
            @NotBlank @Pattern(regexp = "[A-Z]{2}") String country) {
    }

    public record AuthorizationResponse(String authorizationUrl) {
    }

    public record AspspResponse(String name, String country) {
    }

    public record ConnectionResponse(
            String id,
            String aspspName,
            String country,
            Instant accessValidUntil,
            Instant lastSyncedAt,
            List<AccountResponse> accounts) {
    }

    public record SyncResponse(
            int imported,
            int alreadyImported,
            int ignored,
            int accounts,
            Instant syncedAt) {
    }

    public record AccountResponse(
            String uid,
            String name,
            String currency,
            String maskedAccountId,
            List<BalanceResponse> balances) {
    }

    public record BalanceResponse(
            String name,
            String amount,
            String currency,
            String type,
            String referenceDate) {
    }

    public record TransactionResponse(
            String id,
            String amount,
            String currency,
            String direction,
            String description,
            String bookingDate,
            String status) {
    }
}
