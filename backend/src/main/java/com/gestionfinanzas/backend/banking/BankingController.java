package com.gestionfinanzas.backend.banking;

import com.gestionfinanzas.backend.config.CurrentUser;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/banking")
public class BankingController {

    private final BankingService service;
    private final EnableBankingProperties properties;

    public BankingController(BankingService service, EnableBankingProperties properties) {
        this.service = service;
        this.properties = properties;
    }

    @GetMapping("/aspsps")
    public List<BankingDtos.AspspResponse> listAspsps(@RequestParam String country) {
        if (!country.matches("[A-Z]{2}")) {
            throw new IllegalArgumentException("El país debe ser un código ISO de dos letras en mayúsculas");
        }
        return service.listAspsps(country);
    }

    @PostMapping("/authorizations")
    public BankingDtos.AuthorizationResponse startAuthorization(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody BankingDtos.AuthorizationRequest request) {
        return service.startAuthorization(CurrentUser.id(jwt), request);
    }

    @GetMapping("/enablebanking/callback")
    public ResponseEntity<Void> completeAuthorization(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error) {
        String result;
        try {
            if (error != null) {
                service.cancelAuthorization(state);
                result = "cancelled";
            } else {
                service.completeAuthorization(state, code);
                result = "success";
            }
        } catch (BankingException exception) {
            result = "error";
        }
        URI returnUri = UriComponentsBuilder.fromUriString(properties.frontendReturnUrl())
                .replaceQueryParam("banking", result)
                .build()
                .encode()
                .toUri();
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(returnUri).build();
    }

    @GetMapping("/connections")
    public List<BankingDtos.ConnectionResponse> listConnections(@AuthenticationPrincipal Jwt jwt) {
        return service.listConnections(CurrentUser.id(jwt));
    }

    @GetMapping("/connections/{connectionId}/transactions")
    public List<BankingDtos.TransactionResponse> listTransactions(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID connectionId,
            @RequestParam String accountUid,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate effectiveTo = to == null ? LocalDate.now() : to;
        LocalDate effectiveFrom = from == null ? effectiveTo.minusDays(30) : from;
        return service.listTransactions(
                CurrentUser.id(jwt), connectionId, accountUid, effectiveFrom, effectiveTo);
    }

    @PostMapping("/connections/{connectionId}/sync")
    public BankingDtos.SyncResponse sync(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID connectionId) {
        return service.sync(CurrentUser.id(jwt), connectionId);
    }

    @DeleteMapping("/connections/{connectionId}")
    public ResponseEntity<Void> disconnect(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID connectionId) {
        service.disconnect(CurrentUser.id(jwt), connectionId);
        return ResponseEntity.noContent().build();
    }
}
