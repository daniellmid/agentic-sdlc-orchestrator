package com.assessment.urlshortener.service;

import com.assessment.urlshortener.constants.ServiceConstants;
import com.assessment.urlshortener.entity.ShortUrl;
import com.assessment.urlshortener.exception.ApplicationException;
import com.assessment.urlshortener.repository.ShortUrlRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/** Business logic for creating, resolving, and reporting on short URLs. */
@Service
public class UrlShortenerService {

    private final ShortUrlRepository repository;
    private final ShortCodeGenerator codeGenerator;
    private final DestinationValidator destinationValidator;

    public UrlShortenerService(ShortUrlRepository repository, ShortCodeGenerator codeGenerator,
                                DestinationValidator destinationValidator) {
        this.repository = repository;
        this.codeGenerator = codeGenerator;
        this.destinationValidator = destinationValidator;
    }

    @Transactional
    public ShortUrl shorten(String url) {
        destinationValidator.validate(url);
        String code = generateUniqueCode();
        return repository.save(new ShortUrl(code, url, 0L, Instant.now()));
    }

    private String generateUniqueCode() {
        for (int attempt = 0; attempt < ServiceConstants.MAX_CODE_GENERATION_ATTEMPTS; attempt++) {
            String candidate = codeGenerator.generate();
            if (!repository.existsById(candidate)) {
                return candidate;
            }
        }
        throw new ApplicationException(
                500, "INTERNAL_SERVER_ERROR", ServiceConstants.CODE_GENERATION_FAILED_MESSAGE, null);
    }

    @Transactional
    public ShortUrl resolveAndRecordClick(String code) {
        ShortUrl shortUrl = findOrThrow(code);
        shortUrl.setClicks(shortUrl.getClicks() + 1);
        return repository.save(shortUrl);
    }

    @Transactional(readOnly = true)
    public ShortUrl getStats(String code) {
        return findOrThrow(code);
    }

    private ShortUrl findOrThrow(String code) {
        return repository.findById(code)
                .orElseThrow(() -> new ApplicationException(
                        404, "NOT_FOUND", ServiceConstants.CODE_NOT_FOUND_MESSAGE, null));
    }
}
