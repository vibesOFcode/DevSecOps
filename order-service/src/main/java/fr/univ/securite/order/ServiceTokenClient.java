package fr.univ.securite.order;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;

@Component
public class ServiceTokenClient {

    private final RestClient authClient;
    private final String clientId;
    private final String clientSecret;
    private volatile String cachedToken;
    private volatile Instant cachedTokenExpiresAt = Instant.EPOCH;

    public ServiceTokenClient(
            RestClient.Builder restClientBuilder,
            @Value("${services.auth.base-url}") String authBaseUrl,
            @Value("${services.order.client-id}") String clientId,
            @Value("${services.order.client-secret}") String clientSecret) {
        this.authClient = restClientBuilder.baseUrl(authBaseUrl).build();
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public synchronized String requestToken() {
        Instant now = Instant.now();
        if (cachedToken != null && now.isBefore(cachedTokenExpiresAt)) {
            return cachedToken;
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");

        try {
            TokenResponse response = authClient.post()
                    .uri("/oauth2/token")
                    .headers(headers -> headers.setBasicAuth(clientId, clientSecret))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(TokenResponse.class);

            if (response == null || response.access_token() == null
                    || response.access_token().isBlank()) {
                throw new IllegalStateException("No access token returned");
            }

            long lifetime = Math.max(1, response.expires_in());
            this.cachedToken = response.access_token();
            this.cachedTokenExpiresAt = now.plusSeconds(Math.max(1, lifetime - 30));
            return cachedToken;
        } catch (RestClientResponseException exception) {
            throw new IllegalStateException(
                    "Authorization service rejected the service credentials",
                    exception);
        }
    }

    public record TokenResponse(
            String access_token,
            String token_type,
            long expires_in,
            String scope) {
    }
}
