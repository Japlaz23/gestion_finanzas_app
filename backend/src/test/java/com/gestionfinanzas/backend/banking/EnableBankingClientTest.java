package com.gestionfinanzas.backend.banking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class EnableBankingClientTest {

    @Test
    void signsShortLivedApplicationTokenWithEnableBankingClaims() throws Exception {
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
        keyPairGenerator.initialize(2048);
        KeyPair keyPair = keyPairGenerator.generateKeyPair();
        String pem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(keyPair.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----";
        EnableBankingProperties properties = new EnableBankingProperties(
                "test-app-id",
                pem,
                "",
                "http://localhost:8080/api/v1/banking/enablebanking/callback",
                "http://localhost:5173",
                "");
        EnableBankingClient client = new EnableBankingClient(properties);

        SignedJWT token = SignedJWT.parse(client.createApplicationToken());

        assertEquals(JWSAlgorithm.RS256, token.getHeader().getAlgorithm());
        assertEquals("test-app-id", token.getHeader().getKeyID());
        assertEquals("enablebanking.com", token.getJWTClaimsSet().getIssuer());
        assertEquals("api.enablebanking.com", token.getJWTClaimsSet().getAudience().getFirst());
        assertTrue(token.verify(new RSASSAVerifier((RSAPublicKey) keyPair.getPublic())));
        assertTrue(token.getJWTClaimsSet().getExpirationTime().toInstant()
                .isAfter(Instant.now()));
        assertTrue(token.getJWTClaimsSet().getExpirationTime().toInstant()
                .isBefore(Instant.now().plusSeconds(301)));
    }
}
