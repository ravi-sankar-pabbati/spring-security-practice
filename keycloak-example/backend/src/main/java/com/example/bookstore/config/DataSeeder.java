package com.example.bookstore.config;

import java.math.BigDecimal;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import com.example.bookstore.book.Book;
import com.example.bookstore.book.BookRepository;
import com.example.bookstore.order.BookOrder;
import com.example.bookstore.order.OrderRepository;

/**
 * Seeds books and one order per demo user.
 *
 * There are no users here: Keycloak owns them. To seed orders we need each user's "sub",
 * so keycloak/realm-bookstore.json fixes the user ids instead of letting Keycloak generate them.
 */
@Component
public class DataSeeder implements CommandLineRunner {

    /** Must match "id" of the users in keycloak/realm-bookstore.json */
    public static final String ADMIN_SUB = "a1b2c3d4-0000-4000-8000-00000000ad01";
    public static final String USER_SUB = "a1b2c3d4-0000-4000-8000-00000000a5e2";

    private final BookRepository books;
    private final OrderRepository orders;

    public DataSeeder(BookRepository books, OrderRepository orders) {
        this.books = books;
        this.orders = orders;
    }

    @Override
    public void run(String... args) {
        if (books.count() > 0) {
            return;
        }
        Book springSecurity = books.save(new Book("Spring Security in Action", "Laurentiu Spilca", new BigDecimal("49.99")));
        books.save(new Book("Clean Code", "Robert C. Martin", new BigDecimal("37.50")));
        Book ddia = books.save(new Book("Designing Data-Intensive Applications", "Martin Kleppmann", new BigDecimal("55.00")));
        books.save(new Book("Effective Java", "Joshua Bloch", new BigDecimal("45.00")));
        books.save(new Book("OAuth 2 in Action", "Justin Richer, Antonio Sanso", new BigDecimal("44.99")));

        orders.save(new BookOrder(ADMIN_SUB, "admin", ddia, 1));          // order #1: admin's
        orders.save(new BookOrder(USER_SUB, "user", springSecurity, 2)); // order #2: user's
    }
}
