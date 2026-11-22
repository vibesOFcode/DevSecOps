package fr.univ.securite.order;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final RestClient catalogClient;
    private final RestClient paymentClient;
    private final ServiceTokenClient tokenClient;

    public OrderController(
            RestClient.Builder restClientBuilder,
            @Value("${services.catalog.base-url}") String catalogBaseUrl,
            @Value("${services.payment.base-url}") String paymentBaseUrl,
            ServiceTokenClient tokenClient) {
        this.catalogClient = restClientBuilder.baseUrl(catalogBaseUrl).build();
        this.paymentClient = restClientBuilder.baseUrl(paymentBaseUrl).build();
        this.tokenClient = tokenClient;
    }

    @GetMapping("/demo")
    @PreAuthorize("hasRole('CLIENT') and hasAuthority('SCOPE_order.create')")
    public OrderResponse createDemoOrder() {
        String serviceToken = tokenClient.requestToken();
        ProductResponse product = catalogClient.get()
                .uri("/api/catalog/products/demo")
                .headers(headers -> headers.setBearerAuth(serviceToken))
                .retrieve()
                .body(ProductResponse.class);

        if (product == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Le service catalogue a retourne une reponse vide");
        }

        String orderReference = UUID.randomUUID().toString();
        PaymentResponse payment = paymentClient.post()
                .uri("/api/payments")
                .headers(headers -> headers.setBearerAuth(serviceToken))
                .body(new PaymentRequest(orderReference, product.price()))
                .retrieve()
                .body(PaymentResponse.class);

        if (payment == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Le service paiement a retourne une reponse vide");
        }

        return new OrderResponse(orderReference, product, payment);
    }

    public record ProductResponse(String id, String name, BigDecimal price) {
    }

    public record PaymentRequest(String orderReference, BigDecimal amount) {
    }

    public record PaymentResponse(String paymentId, String orderReference, BigDecimal amount, String status) {
    }

    public record OrderResponse(String orderReference, ProductResponse product, PaymentResponse payment) {
    }
}
