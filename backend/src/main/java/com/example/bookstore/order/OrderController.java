package com.example.bookstore.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.example.bookstore.book.BookRepository;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    public record OrderRequest(@NotNull Long bookId, @Min(1) @Max(10) int quantity) {
    }

    public record OrderResponse(Long id, String username, Long bookId, String bookTitle,
                                int quantity, BigDecimal total, Instant createdAt) {
        static OrderResponse from(BookOrder o) {
            return new OrderResponse(o.getId(), o.getUsername(), o.getBook().getId(), o.getBook().getTitle(),
                    o.getQuantity(), o.getBook().getPrice().multiply(BigDecimal.valueOf(o.getQuantity())),
                    o.getCreatedAt());
        }
    }

    private final OrderRepository orders;
    private final BookRepository books;

    public OrderController(OrderRepository orders, BookRepository books) {
        this.orders = orders;
        this.books = books;
    }

    /** USER: place an order. The owner comes from the token's "sub" claim. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public OrderResponse place(@Valid @RequestBody OrderRequest req, @AuthenticationPrincipal Jwt jwt) {
        var book = books.findById(req.bookId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Book not found"));
        return OrderResponse.from(orders.save(new BookOrder(jwt.getSubject(), book, req.quantity())));
    }

    /** USER: only their own orders. */
    @GetMapping("/me")
    @Transactional(readOnly = true)
    public List<OrderResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return orders.findByUsernameOrderByCreatedAtDesc(jwt.getSubject()).stream()
                .map(OrderResponse::from).toList();
    }

    /**
     * Ownership check: load first, then decide. A USER asking for someone else's
     * order id gets 403. This prevents IDOR (Insecure Direct Object Reference).
     */
    @GetMapping("/{id}")
    @PostAuthorize("returnObject.username() == authentication.name or hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public OrderResponse one(@PathVariable Long id) {
        return orders.findById(id).map(OrderResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    }

    /** ADMIN: every order in the system. */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public List<OrderResponse> all() {
        return orders.findAllByOrderByCreatedAtDesc().stream().map(OrderResponse::from).toList();
    }
}
