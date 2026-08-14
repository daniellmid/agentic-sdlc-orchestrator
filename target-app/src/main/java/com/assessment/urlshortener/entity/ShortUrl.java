package com.assessment.urlshortener.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * The Base62 short code is the natural primary key — a surrogate UUID would
 * add a column, an index, and a lookup for nothing the product needs.
 */
@Entity
@Table(name = "short_urls")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ShortUrl {

    @Id
    @Column(name = "code", nullable = false, updatable = false, length = 16)
    private String code;

    @Column(name = "original_url", nullable = false, length = 2048)
    private String originalUrl;

    @Column(name = "clicks", nullable = false)
    private long clicks;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
