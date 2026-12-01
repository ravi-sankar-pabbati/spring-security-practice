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

    /**
     * Owner = the token's "sub" claim: Keycloak's user id (a UUID). Every ownership check uses this.
     * Usernames can be changed in Keycloak; "sub" never changes and is never reused.
     */
    @Column(nullable = false)
    private String ownerSub;

    /** Copied from "preferred_username" when the order is placed. For display only, never for checks. */
    @Column(nullable = false)
    private String ownerUsername;

    @ManyToOne(optional = false)
    private Book book;

    private int quantity;

    @Column(nullable = false)
    private Instant createdAt;

    protected BookOrder() {
    }

    public BookOrder(String ownerSub, String ownerUsername, Book book, int quantity) {
        this.ownerSub = ownerSub;
        this.ownerUsername = ownerUsername;
        this.book = book;
        this.quantity = quantity;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getOwnerSub() {
        return ownerSub;
    }

    public String getOwnerUsername() {
        return ownerUsername;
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
