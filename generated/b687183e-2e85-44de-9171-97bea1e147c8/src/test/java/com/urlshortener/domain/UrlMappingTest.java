package com.urlshortener.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class UrlMappingTest {

    @Test
    void constructor_whenValidInputs_initializesFieldsCorrectly() {
        // Arrange
        String shortCode = "abc123";
        String longUrl = "https://example.com";
        Instant beforeCreation = Instant.now();

        // Act
        UrlMapping mapping = new UrlMapping(shortCode, longUrl);
        Instant afterCreation = Instant.now();

        // Assert
        assertThat(mapping.getShortCode()).isEqualTo(shortCode);
        assertThat(mapping.getLongUrl()).isEqualTo(longUrl);
        assertThat(mapping.getClickCount()).isEqualTo(0L);
        assertThat(mapping.getCreatedAt())
            .isNotNull()
            .isAfterOrEqualTo(beforeCreation)
            .isBeforeOrEqualTo(afterCreation);
        assertThat(mapping.getId()).isNull();
    }

    @Test
    void constructor_whenCalled_setsClickCountToZero() {
        // Act
        UrlMapping mapping = new UrlMapping("abc123", "https://example.com");

        // Assert
        assertThat(mapping.getClickCount()).isEqualTo(0L);
    }

    @Test
    void constructor_whenCalled_setsCreatedAtToCurrentTime() {
        // Arrange
        Instant beforeCreation = Instant.now();

        // Act
        UrlMapping mapping = new UrlMapping("abc123", "https://example.com");

        // Assert
        Instant afterCreation = Instant.now();
        assertThat(mapping.getCreatedAt())
            .isAfterOrEqualTo(beforeCreation)
            .isBeforeOrEqualTo(afterCreation);
    }

    @Test
    void getShortCode_whenEntityCreated_returnsConstructorValue() {
        // Arrange
        String expectedShortCode = "xYz789";
        UrlMapping mapping = new UrlMapping(expectedShortCode, "https://example.com");

        // Act
        String actualShortCode = mapping.getShortCode();

        // Assert
        assertThat(actualShortCode).isEqualTo(expectedShortCode);
    }

    @Test
    void getLongUrl_whenEntityCreated_returnsConstructorValue() {
        // Arrange
        String expectedLongUrl = "https://very-long-example-url.com/path";
        UrlMapping mapping = new UrlMapping("abc123", expectedLongUrl);

        // Act
        String actualLongUrl = mapping.getLongUrl();

        // Assert
        assertThat(actualLongUrl).isEqualTo(expectedLongUrl);
    }

    @Test
    void getClickCount_afterConstruction_returnsZero() {
        // Arrange
        UrlMapping mapping = new UrlMapping("abc123", "https://example.com");

        // Act
        Long clickCount = mapping.getClickCount();

        // Assert
        assertThat(clickCount).isEqualTo(0L);
    }

    @Test
    void getId_beforePersistence_returnsNull() {
        // Arrange
        UrlMapping mapping = new UrlMapping("abc123", "https://example.com");

        // Act
        Long id = mapping.getId();

        // Assert
        assertThat(id).isNull();
    }
}
