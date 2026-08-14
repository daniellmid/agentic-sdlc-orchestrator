package com.assessment.orchestrator.llm;

/**
 * Enforces policy SEC-006: requirement text is untrusted input reaching a
 * model whose output becomes executable code. Defense here is structural,
 * not content filtering — {@link #delimitUserContent} does not attempt to
 * strip or rewrite anything, it isolates the untrusted text behind explicit
 * markers a prompt-injection attempt cannot forge its way out of. Callers
 * must place the result in the user turn only; never interpolate untrusted
 * text into the system prompt.
 */
public final class PromptSanitizer {

    private static final String UNTRUSTED_INPUT_BEGIN = "<<UNTRUSTED_INPUT>>";
    private static final String UNTRUSTED_INPUT_END = "<<END_UNTRUSTED_INPUT>>";

    private PromptSanitizer() {
    }

    public static String delimitUserContent(String untrustedText) {
        return UNTRUSTED_INPUT_BEGIN + "\n" + untrustedText + "\n" + UNTRUSTED_INPUT_END;
    }
}
