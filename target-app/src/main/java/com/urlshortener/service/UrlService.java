package com.urlshortener.service;

import com.urlshortener.entity.ShortenedUrl;
import com.urlshortener.exception.ApplicationException;
import com.urlshortener.exception.InvalidUrlException;
import com.urlshortener.exception.UrlNotFoundException;
import com.urlshortener.model.ShortUrlResponse;
import com.urlshortener.repository.UrlRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.regex.Pattern;

@Service
public class UrlService {
    private static final Pattern URL_PATTERN = Pattern.compile(
        "^https?://[^\\s/$.?#].[^\\s]*$",
        Pattern.CASE_INSENSITIVE
    );
    private static final int MAX_URL_LENGTH = 2048;
    
    private final UrlRepository urlRepository;
    private final ShortCodeGenerator shortCodeGenerator;

    public UrlService(UrlRepository urlRepository, ShortCodeGenerator shortCodeGenerator) {
        this.urlRepository = urlRepository;
        this.shortCodeGenerator = shortCodeGenerator;
    }

    @Transactional
    public ShortUrlResponse shortenUrl(String longUrl) throws ApplicationException {
        validateUrl(longUrl);
        
        String shortCode = shortCodeGenerator.generateUniqueShortCode();
        
        ShortenedUrl entity = new ShortenedUrl();
        entity.setShortCode(shortCode);
        entity.setOriginalUrl(longUrl);
        entity.setCreatedAt(LocalDateTime.now());
        
        urlRepository.save(entity);
        
        return new ShortUrlResponse(shortCode, longUrl);
    }

    @Transactional(readOnly = true)
    public String getOriginalUrl(String shortCode) throws ApplicationException {
        return urlRepository.findByShortCode(shortCode)
            .map(ShortenedUrl::getOriginalUrl)
            .orElseThrow(() -> new UrlNotFoundException("Short code not found: " + shortCode));
    }

    private void validateUrl(String url) throws ApplicationException {
        if (url == null || url.isBlank()) {
            throw new InvalidUrlException("URL cannot be empty");
        }
        
        if (url.length() > MAX_URL_LENGTH) {
            throw new InvalidUrlException("URL exceeds maximum length of " + MAX_URL_LENGTH);
        }
        
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw new InvalidUrlException("URL must start with http:// or https://");
        }
        
        if (!URL_PATTERN.matcher(url).matches()) {
            throw new InvalidUrlException("Invalid URL format");
        }
    }
}