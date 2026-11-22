package fr.univ.securite.payment;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.UUID;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    @PostMapping
    @PreAuthorize("hasRole('SERVICE') and hasAuthority('SCOPE_payment.create')")
    public PaymentResponse createPayment(@RequestBody PaymentRequest request) {
        return new PaymentResponse(
                UUID.randomUUID().toString(),
                request.orderReference(),
                request.amount(),
                "ACCEPTED");
    }

    public record PaymentRequest(String orderReference, BigDecimal amount) {
    }

    public record PaymentResponse(String paymentId, String orderReference, BigDecimal amount, String status) {
    }
}
