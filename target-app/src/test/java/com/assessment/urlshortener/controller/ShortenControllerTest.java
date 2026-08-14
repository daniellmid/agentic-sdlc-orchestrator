package com.assessment.urlshortener.controller;

import com.assessment.urlshortener.entity.ShortUrl;
import com.assessment.urlshortener.exception.ApplicationException;
import com.assessment.urlshortener.service.UrlShortenerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ShortenController.class)
class ShortenControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UrlShortenerService service;

    @Test
    void shorten_whenUrlIsValid_returns201WithCodeAndShortUrl() throws Exception {
        ShortUrl entity = new ShortUrl("abc1234", "https://example.com", 0L, Instant.now());
        when(service.shorten("https://example.com")).thenReturn(entity);

        mockMvc.perform(post("/api/shorten")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://example.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("abc1234"))
                .andExpect(jsonPath("$.shortUrl").value(org.hamcrest.Matchers.endsWith("/abc1234")));
    }

    @Test
    void shorten_whenUrlSchemeIsDisallowed_returns400() throws Exception {
        mockMvc.perform(post("/api/shorten")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"javascript:alert(1)\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("BAD_REQUEST"));
    }

    @Test
    void stats_whenCodeExists_returns200WithStats() throws Exception {
        ShortUrl entity = new ShortUrl("abc1234", "https://example.com", 5L, Instant.parse("2026-01-01T00:00:00Z"));
        when(service.getStats("abc1234")).thenReturn(entity);

        mockMvc.perform(get("/api/abc1234/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("abc1234"))
                .andExpect(jsonPath("$.clicks").value(5));
    }

    @Test
    void stats_whenCodeDoesNotExist_returns404() throws Exception {
        when(service.getStats(eq("missing")))
                .thenThrow(new ApplicationException(404, "NOT_FOUND", "No short URL found for the given code", null));

        mockMvc.perform(get("/api/missing/stats"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value("NOT_FOUND"));
    }
}
