package com.bugscope.agent;

/** JUnit raporundan okunan basarisiz test. */
public record FailedTest(String name, String message, String stackTrace, String log) {
}
