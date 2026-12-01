package com.example.bookstore.config;

import java.math.BigDecimal;
import java.util.Set;

import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.example.bookstore.book.Book;
import com.example.bookstore.book.BookRepository;
import com.example.bookstore.user.Role;
import com.example.bookstore.user.User;
import com.example.bookstore.user.UserRepository;

/** Demo accounts for local practice: admin/admin123 and user/user123. */
@Component
public class DataSeeder implements CommandLineRunner {

    private final UserRepository users;
    private final BookRepository books;
    private final PasswordEncoder encoder;

    public DataSeeder(UserRepository users, BookRepository books, PasswordEncoder encoder) {
        this.users = users;
        this.books = books;
        this.encoder = encoder;
    }

    @Override
    public void run(String... args) {
        if (users.count() == 0) {
            users.save(new User("admin", encoder.encode("admin123"), Set.of(Role.ADMIN, Role.USER)));
            users.save(new User("user", encoder.encode("user123"), Set.of(Role.USER)));
        }
        if (books.count() == 0) {
            books.save(new Book("Spring Security in Action", "Laurentiu Spilca", new BigDecimal("49.99")));
            books.save(new Book("Clean Code", "Robert C. Martin", new BigDecimal("37.50")));
            books.save(new Book("Designing Data-Intensive Applications", "Martin Kleppmann", new BigDecimal("55.00")));
            books.save(new Book("Effective Java", "Joshua Bloch", new BigDecimal("45.00")));
        }
    }
}
