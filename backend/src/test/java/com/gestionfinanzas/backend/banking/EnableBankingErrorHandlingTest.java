package com.gestionfinanzas.backend.banking;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import org.junit.jupiter.api.Test;

class EnableBankingErrorHandlingTest {

    @Test
    void extractsSanitizedProviderErrorDetail() {
        assertThat(EnableBankingClient.providerErrorDetail("""
                {"code":422,"error":"REDIRECT_URI_NOT_ALLOWED","message":"Redirect URI not allowed"}
                """)).isEqualTo("REDIRECT_URI_NOT_ALLOWED");
        assertThat(EnableBankingClient.providerErrorDetail("""
                {"message":"Wrong <b>value</b>\\n for valid_until"}
                """)).isEqualTo("Wrong b value /b for valid_until");
        assertThat(EnableBankingClient.providerErrorDetail("<html>Bad gateway</html>")).isEmpty();
        assertThat(EnableBankingClient.providerErrorDetail("")).isEmpty();
    }

    @Test
    void acceptsOnlyHttpsEnableBankingAuthorizationUrls() {
        assertThat(BankingService.isEnableBankingUrl(URI.create("https://auth.enablebanking.com/x?y=1"))).isTrue();
        assertThat(BankingService.isEnableBankingUrl(URI.create("https://tilisy.enablebanking.com/x"))).isTrue();
        assertThat(BankingService.isEnableBankingUrl(URI.create("http://auth.enablebanking.com/x"))).isFalse();
        assertThat(BankingService.isEnableBankingUrl(URI.create("https://enablebanking.com.evil.com/x"))).isFalse();
        assertThat(BankingService.isEnableBankingUrl(URI.create("https://evilenablebanking.com/x"))).isFalse();
        assertThat(BankingService.isEnableBankingUrl(URI.create("https://user@auth.enablebanking.com/x"))).isFalse();
        assertThat(BankingService.isEnableBankingUrl(URI.create("https://auth.enablebanking.com:8443/x"))).isFalse();
    }

    @Test
    void consentNeverExceedsTheBankMaximum() {
        long ninetyDays = 90L * 24 * 3600;
        assertThat(BankingService.consentSeconds(ninetyDays, 0)).isEqualTo(ninetyDays);
        assertThat(BankingService.consentSeconds(ninetyDays, 180L * 24 * 3600)).isEqualTo(ninetyDays);
        assertThat(BankingService.consentSeconds(ninetyDays, 30L * 24 * 3600)).isEqualTo(30L * 24 * 3600 - 3600);
        assertThat(BankingService.consentSeconds(ninetyDays, 3600)).isEqualTo(3600);
    }
}
