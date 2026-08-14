package com.assessment.urlshortener.controller;

import com.assessment.urlshortener.entity.ShortUrl;
import com.assessment.urlshortener.exception.ApplicationException;
import com.assessment.urlshortener.service.UrlShortenerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RedirectController.class)
class RedirectControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UrlShortenerService service;

    @Test
    void redirect_whenCodeExists_returns302WithLocationHeader() throws Exception {
        ShortUrl entity = new ShortUrl("abc1234", "https://example.com/page", 1L, Instant.now());
        when(service.resolveAndRecordClick("abc1234")).thenReturn(entity);

        mockMvc.perform(get("/abc1234"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://example.com/page"));
    }

    @Test
    void redirect_whenCodeDoesNotExist_returns404() throws Exception {
        when(service.resolveAndRecordClick(eq("missing")))
                .thenThrow(new ApplicationException(404, "NOT_FOUND", "No short URL found for the given code", null));

        mockMvc.perform(get("/missing"))
                .andExpect(status().isNotFound());
    }
}
