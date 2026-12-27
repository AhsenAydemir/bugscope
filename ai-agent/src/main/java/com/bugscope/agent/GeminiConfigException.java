package com.bugscope.agent;

/** API anahtari eksik/yanlis veya istek hatali: duzeltilmesi gereken bir ayar sorunu. */
public class GeminiConfigException extends RuntimeException {
    public GeminiConfigException(String message) {
        super(message);
    }
}
