package com.bugscope.exception;

/** Aranan kayit veritabaninda yoksa firlatilir. */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
