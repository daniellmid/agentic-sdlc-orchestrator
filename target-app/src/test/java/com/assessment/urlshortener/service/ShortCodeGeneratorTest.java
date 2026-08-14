package com.assessment.urlshortener.service;

import com.assessment.urlshortener.constants.ServiceConstants;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShortCodeGeneratorTest {

    private final ShortCodeGenerator generator = new ShortCodeGenerator();

    @Test
    void generate_whenCalled_returnsCodeOfConfiguredLength() {
        String code = generator.generate();

        assertEquals(ServiceConstants.SHORT_CODE_LENGTH, code.length());
        assertTrue(code.chars().allMatch(c -> ServiceConstants.BASE62_ALPHABET.indexOf(c) >= 0));
    }

    @Test
    void generate_whenCalledTwice_returnsDifferentCodes() {
        String first = generator.generate();
        String second = generator.generate();

        assertNotEquals(first, second);
    }
}
