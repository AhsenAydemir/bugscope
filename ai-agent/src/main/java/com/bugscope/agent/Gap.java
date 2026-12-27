package com.bugscope.agent;

/** Yapay zekanin buldugu eksik test durumu (oneri). */
public record Gap(String rule, String description, String priority) {
}
