package com.urlshortener.domain;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class UrlMappingIntegrationTest {

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void persist_whenValidEntity_assignsGeneratedId() {
        // Arrange
        UrlMapping mapping = new UrlMapping("abc123", "https://example.com");

        // Act
        UrlMapping persisted = entityManager.persistAndFlush(mapping);

        // Assert
        assertThat(persisted.getId()).isNotNull().isPositive();
    }

    @Test
    void persist_whenValidEntity_preservesAllFields() {
        // Arrange
        String shortCode = "xYz789";
        String longUrl = "https://example.com/very-long-path";
        UrlMapping mapping = new UrlMapping(shortCode, longUrl);
        Instant createdAt = mapping.getCreatedAt();

        // Act
        entityManager.persistAndFlush(mapping);
        entityManager.clear();
        UrlMapping retrieved = entityManager.find(UrlMapping.class, mapping.getId());

        // Assert
        assertThat(retrieved).isNotNull();
        assertThat(retrieved.getShortCode()).isEqualTo(shortCode);
        assertThat(retrieved.getLongUrl()).isEqualTo(longUrl);
        assertThat(retrieved.getClickCount()).isEqualTo(0L);
        assertThat(retrieved.getCreatedAt()).isEqualTo(createdAt);
    }

    @Test
    void persist_whenShortCodeIsSixChars_succeeds() {
        // Arrange
        UrlMapping mapping = new UrlMapping("123456", "https://example.com");

        // Act
        UrlMapping persisted = entityManager.persistAndFlush(mapping);

        // Assert
        assertThat(persisted.getId()).isNotNull();
        assertThat(persisted.getShortCode()).hasSize(6);
    }

    @Test
    void uniqueIndex_whenDuplicateShortCode_preventsInsertion() {
        // Arrange
        UrlMapping first = new UrlMapping("abc123", "https://first.com");
        entityManager.persistAndFlush(first);
        entityManager.clear();

        UrlMapping duplicate = new UrlMapping("abc123", "https://second.com");

        // Act & Assert
        org.junit.jupiter.api.Assertions.assertThrows(
            org.springframework.dao.DataIntegrityViolationException.class,
            () -> entityManager.persistAndFlush(duplicate)
        );
    }

    @Test
    void createdAt_afterPersistence_remainsImmutable() {
        // Arrange
        UrlMapping mapping = new UrlMapping("abc123", "https://example.com");
        Instant originalCreatedAt = mapping.getCreatedAt();
        entityManager.persistAndFlush(mapping);
        entityManager.clear();

        // Act
        UrlMapping retrieved = entityManager.find(UrlMapping.class, mapping.getId());

        // Assert
        assertThat(retrieved.getCreatedAt()).isEqualTo(originalCreatedAt);
    }
}
