package fr.univ.securite.auth;

import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TokenControllerTest {

    private TokenController controller;

    @BeforeEach
    void setUp() throws Exception {
        RSAKey key = new RSAKeyGenerator(2048).keyID("test-key").generate();
        controller = new TokenController(key, "http://localhost:8081");
    }

    @Test
    void issuesSignedDemoClientTokenWithCorrectScopeAndRole() throws Exception {
        String authorization = "Basic "
                + java.util.Base64.getEncoder()
                .encodeToString("demo-client:demo-client-secret".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        TokenController.TokenResponse response =
                controller.token(authorization, "client_credentials", null);

        assertEquals("Bearer", response.token_type());
        assertEquals("order.create", response.scope());
        assertTrue(response.expires_in() > 0);

        SignedJWT jwt = SignedJWT.parse(response.access_token());
        assertEquals("http://localhost:8081", jwt.getJWTClaimsSet().getIssuer());
        assertEquals("demo-client", jwt.getJWTClaimsSet().getSubject());
        assertEquals("order.create", jwt.getJWTClaimsSet().getStringClaim("scope"));
        assertTrue(jwt.getJWTClaimsSet().getStringListClaim("roles").contains("CLIENT"));
    }

    @Test
    void issuesServiceTokenWithInterserviceScopes() throws Exception {
        String authorization = "Basic "
                + java.util.Base64.getEncoder()
                .encodeToString("order-service:order-service-secret".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        TokenController.TokenResponse response =
                controller.token(authorization, "client_credentials", null);

        assertTrue(response.scope().contains("catalog.read"));
        assertTrue(response.scope().contains("payment.create"));

        SignedJWT jwt = SignedJWT.parse(response.access_token());
        assertTrue(jwt.getJWTClaimsSet().getStringListClaim("roles").contains("SERVICE"));
    }

    @Test
    void rejectsInvalidClientCredentials() {
        String authorization = "Basic "
                + java.util.Base64.getEncoder()
                .encodeToString("unknown:wrong-secret".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.token(authorization, "client_credentials", null));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
    }

    @Test
    void rejectsUnsupportedGrantType() {
        String authorization = "Basic "
                + java.util.Base64.getEncoder()
                .encodeToString("demo-client:demo-client-secret".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.token(authorization, "authorization_code", null));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void rejectsScopeOutsideTheClientPermissions() {
        String authorization = "Basic "
                + java.util.Base64.getEncoder()
                .encodeToString("demo-client:demo-client-secret".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.token(authorization, "client_credentials", "payment.create"));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void publishesPublicJwksWithoutPrivateKeyMaterial() {
        java.util.Map<String, Object> jwks = controller.jwks();

        assertNotNull(jwks);
        assertFalse(jwks.toString().contains("\"d\""));
    }
}
