package com.urlshortener.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "url_mappings", indexes = {
    @Index(name = "idx_short_code", columnList = "short_code", unique = true)
})
public class UrlMapping {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "short_code", nullable = false, unique = true, length = 6)
    private String shortCode;
    
    @Column(name = "long_url", nullable = false, length = 2048)
    private String longUrl;
    
    @Column(name = "click_count", nullable = false)
    private Long clickCount;
    
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    
    protected UrlMapping() {
    }
    
    public UrlMapping(String shortCode, String longUrl) {
        this.shortCode = shortCode;
        this.longUrl = longUrl;
        this.clickCount = 0L;
        this.createdAt = Instant.now();
    }
    
    public Long getId() {
        return id;
    }
    
    public String getShortCode() {
        return shortCode;
    }
    
    public String getLongUrl() {
        return longUrl;
    }
    
    public Long getClickCount() {
        return clickCount;
    }
    
    public Instant getCreatedAt() {
        return createdAt;
    }
}