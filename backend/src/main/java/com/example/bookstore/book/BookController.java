package com.example.bookstore.book;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/books")
public class BookController {

    public record BookRequest(@NotBlank String title, @NotBlank String author,
                              @NotNull @DecimalMin("0.0") BigDecimal price) {
    }

    public record BookResponse(Long id, String title, String author, BigDecimal price) {
        static BookResponse from(Book b) {
            return new BookResponse(b.getId(), b.getTitle(), b.getAuthor(), b.getPrice());
        }
    }

    private final BookRepository books;

    public BookController(BookRepository books) {
        this.books = books;
    }

    // ---------- public (see SecurityConfig) ----------

    @GetMapping
    public List<BookResponse> list() {
        return books.findAll().stream().map(BookResponse::from).toList();
    }

    @GetMapping("/{id}")
    public BookResponse get(@PathVariable Long id) {
        return BookResponse.from(find(id));
    }

    // ---------- admin only ----------
    // Protected TWICE on purpose: by the URL rule in SecurityConfig AND by @PreAuthorize here.
    // Defense in depth - if someone edits the URL rules, the method is still safe.

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public BookResponse create(@Valid @RequestBody BookRequest req) {
        return BookResponse.from(books.save(new Book(req.title(), req.author(), req.price())));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public BookResponse update(@PathVariable Long id, @Valid @RequestBody BookRequest req) {
        Book book = find(id);
        book.update(req.title(), req.author(), req.price());
        return BookResponse.from(book);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(@PathVariable Long id) {
        books.delete(find(id));
    }

    private Book find(Long id) {
        return books.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Book not found"));
    }
}
