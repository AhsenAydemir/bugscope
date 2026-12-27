package com.bugscope.agent;

/** Gemini'ye ulasilamadi veya ucretsiz sinir doldu. Agent yedek senaryolara gecer. */
public class GeminiUnavailableException extends Exception {
    public GeminiUnavailableException(String message) {
        super(message);
    }
}
