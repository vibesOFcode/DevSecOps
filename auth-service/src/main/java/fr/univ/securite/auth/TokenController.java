package fr.univ.securite.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
public class TokenController {

    private static final long TOKEN_LIFETIME_SECONDS = 600;

    private final RSAKey signingKey;
    private final String issuer;

    public TokenController(RSAKey signingKey, @Value("${security.token.issuer}") String issuer) {
        this.signingKey = signingKey;
        this.issuer = issuer;
    }

    @PostMapping(value = "/oauth2/token", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public TokenResponse token(
            @RequestHeader("Authorization") String authorization,
            @RequestParam("grant_type") String grantType,
            @RequestParam(value = "scope", required = false) String requestedScope) throws JOSEException {

        if (!"client_credentials".equals(grantType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported grant type");
        }

        Credentials credentials = readBasicCredentials(authorization);
        ClientRegistration client = clients().get(credentials.clientId());
        if (client == null || !client.secret().equals(credentials.secret())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid client credentials");
        }

        Set<String> grantedScopes = client.scopes();
        if (requestedScope != null && !requestedScope.isBlank()) {
            Set<String> requestedScopes = Set.of(requestedScope.trim().split("\\s+"));
            if (!grantedScopes.containsAll(requestedScopes)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "One or more requested scopes are not allowed");
            }
            grantedScopes = new LinkedHashSet<>(requestedScopes);
        }

        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plusSeconds(TOKEN_LIFETIME_SECONDS);

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject(client.id())
                .audience("interservices-api")
                .issueTime(Date.from(issuedAt))
                .expirationTime(Date.from(expiresAt))
                .jwtID(UUID.randomUUID().toString())
                .claim("scope", String.join(" ", grantedScopes))
                .claim("roles", client.roles())
                .build();

        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID(signingKey.getKeyID())
                        .build(),
                claims);
        jwt.sign(new RSASSASigner(signingKey));

        return new TokenResponse(
                jwt.serialize(),
                "Bearer",
                TOKEN_LIFETIME_SECONDS,
                String.join(" ", grantedScopes));
    }

    @GetMapping("/.well-known/jwks.json")
    public Map<String, Object> jwks() {
        return new JWKSet(signingKey.toPublicJWK()).toJSONObject();
    }

    private Credentials readBasicCredentials(String authorization) {
        if (authorization == null || !authorization.regionMatches(true, 0, "Basic ", 0, 6)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing Basic authentication");
        }
        String encoded = authorization.substring(6).trim();
        String decoded;
        try {
            decoded = new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Basic authentication");
        }
        int separator = decoded.indexOf(':');
        if (separator < 1) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Basic authentication");
        }
        return new Credentials(decoded.substring(0, separator), decoded.substring(separator + 1));
    }

    private Map<String, ClientRegistration> clients() {
        Map<String, ClientRegistration> clients = new LinkedHashMap<>();
        clients.put("demo-client", new ClientRegistration(
                "demo-client",
                "demo-client-secret",
                Set.of("order.create"),
                List.of("CLIENT")));
        clients.put("order-service", new ClientRegistration(
                "order-service",
                "order-service-secret",
                new LinkedHashSet<>(List.of("catalog.read", "payment.create")),
                List.of("SERVICE")));
        return clients;
    }

    private record Credentials(String clientId, String secret) {
    }

    private record ClientRegistration(
            String id,
            String secret,
            Set<String> scopes,
            List<String> roles) {
    }

    public record TokenResponse(
            String access_token,
            String token_type,
            long expires_in,
            String scope) {
    }
}
