package com.example.bookstore.order;

import java.time.Instant;

import com.example.bookstore.book.Book;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "orders") // "order" is a reserved SQL word
public class BookOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Owner of the order - taken from the JWT, never from the request body. */
    @Column(nullable = false)
    private String username;

    @ManyToOne(optional = false)
    private Book book;

    private int quantity;

    @Column(nullable = false)
    private Instant createdAt;

    protected BookOrder() {
    }

    public BookOrder(String username, Book book, int quantity) {
        this.username = username;
        this.book = book;
        this.quantity = quantity;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public Book getBook() {
        return book;
    }

    public int getQuantity() {
        return quantity;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
