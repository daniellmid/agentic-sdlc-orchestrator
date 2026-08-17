package com.example.urlshortener.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;

/**
 * Domain entity representing a URL mapping with optional custom alias and expiration.
 * 
 * ASSUMPTIONS (pending clarification):
 * - Aliases are case-insensitive and stored lowercase
 * - Expiration is absolute timestamp (nullable)
 * - Expired entries remain in DB (soft-delete via query filter)
 */
@Entity
@Table(name = "url_mappings", indexes = {
    @Index(name = "idx_alias", columnList = "alias", unique = true),
    @Index(name = "idx_expires_at", columnList = "expiresAt")
})
public class UrlMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String alias;

    @Column(nullable = false, length = 2048)
    private String targetUrl;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column
    private Instant expiresAt;

    @Column(nullable = false)
    private boolean customAlias;

    protected UrlMapping() {
        // JPA constructor
    }

    public UrlMapping(String alias, String targetUrl, Instant expiresAt, boolean customAlias) {
        this.alias = Objects.requireNonNull(alias, "Alias cannot be null").toLowerCase();
        this.targetUrl = Objects.requireNonNull(targetUrl, "Target URL cannot be null");
        this.createdAt = Instant.now();
        this.expiresAt = expiresAt;
        this.customAlias = customAlias;
    }

    public boolean isExpired() {
        return expiresAt != null && Instant.now().isAfter(expiresAt);
    }

    public Long getId() {
        return id;
    }

    public String getAlias() {
        return alias;
    }

    public String getTargetUrl() {
        return targetUrl;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public boolean isCustomAlias() {
        return customAlias;
    }
}
