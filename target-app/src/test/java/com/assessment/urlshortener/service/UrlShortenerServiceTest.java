package com.assessment.urlshortener.service;

import com.assessment.urlshortener.entity.ShortUrl;
import com.assessment.urlshortener.exception.ApplicationException;
import com.assessment.urlshortener.repository.ShortUrlRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UrlShortenerServiceTest {

    @Mock
    private ShortUrlRepository repository;

    @Mock
    private ShortCodeGenerator codeGenerator;

    @Mock
    private DestinationValidator destinationValidator;

    @InjectMocks
    private UrlShortenerService service;

    @Test
    void shorten_whenUrlIsValid_generatesUniqueCodeAndSaves() {
        when(codeGenerator.generate()).thenReturn("abc1234");
        when(repository.existsById("abc1234")).thenReturn(false);
        when(repository.save(any(ShortUrl.class))).thenAnswer(inv -> inv.getArgument(0));

        ShortUrl result = service.shorten("https://example.com");

        assertEquals("abc1234", result.getCode());
        assertEquals("https://example.com", result.getOriginalUrl());
        verify(destinationValidator).validate("https://example.com");
    }

    @Test
    void shorten_whenGeneratedCodeCollides_retriesUntilUniqueCodeFound() {
        when(codeGenerator.generate()).thenReturn("dup0001", "dup0001", "fresh01");
        when(repository.existsById("dup0001")).thenReturn(true);
        when(repository.existsById("fresh01")).thenReturn(false);
        when(repository.save(any(ShortUrl.class))).thenAnswer(inv -> inv.getArgument(0));

        ShortUrl result = service.shorten("https://example.com");

        assertEquals("fresh01", result.getCode());
        verify(codeGenerator, times(3)).generate();
    }

    @Test
    void resolveAndRecordClick_whenCodeExists_incrementsClicksAndSaves() {
        ShortUrl existing = new ShortUrl("abc1234", "https://example.com", 5L, Instant.now());
        when(repository.findById("abc1234")).thenReturn(Optional.of(existing));
        when(repository.save(any(ShortUrl.class))).thenAnswer(inv -> inv.getArgument(0));

        ShortUrl result = service.resolveAndRecordClick("abc1234");

        assertEquals(6L, result.getClicks());
    }

    @Test
    void resolveAndRecordClick_whenCodeDoesNotExist_throwsApplicationException() {
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThrows(ApplicationException.class, () -> service.resolveAndRecordClick("missing"));
    }

    @Test
    void getStats_whenCodeExists_returnsShortUrl() {
        ShortUrl existing = new ShortUrl("abc1234", "https://example.com", 5L, Instant.now());
        when(repository.findById("abc1234")).thenReturn(Optional.of(existing));

        ShortUrl result = service.getStats("abc1234");

        assertEquals("abc1234", result.getCode());
    }

    @Test
    void getStats_whenCodeDoesNotExist_throwsApplicationException() {
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThrows(ApplicationException.class, () -> service.getStats("missing"));
    }
}
