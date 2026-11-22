package fr.univ.securite.catalog;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/catalog/products")
public class ProductController {

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('SERVICE') and hasAuthority('SCOPE_catalog.read')")
    public ProductResponse getProduct(@PathVariable String id) {
        if (!"demo".equals(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Produit introuvable");
        }
        return new ProductResponse(id, "Produit de demonstration", new BigDecimal("25.00"));
    }

    public record ProductResponse(String id, String name, BigDecimal price) {
    }
}
