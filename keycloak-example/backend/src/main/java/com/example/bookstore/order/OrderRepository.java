package com.example.bookstore.order;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<BookOrder, Long> {

    List<BookOrder> findByOwnerSubOrderByCreatedAtDesc(String ownerSub);

    List<BookOrder> findAllByOrderByCreatedAtDesc();
}
