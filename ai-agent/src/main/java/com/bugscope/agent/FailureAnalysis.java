package com.bugscope.agent;

/** Basarisiz bir test icin yapay zekanin aciklamasi. */
public record FailureAnalysis(String probableCause, String whereToLook, String suspect, String severity) {
}
