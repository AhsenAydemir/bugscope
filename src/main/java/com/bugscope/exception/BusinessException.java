package com.bugscope.exception;

/** Is kurali ihlal edildiginde firlatilir (ornegin gecersiz durum gecisi, mukerrer kayit). */
public class BusinessException extends RuntimeException {
    public BusinessException(String message) {
        super(message);
    }
}
