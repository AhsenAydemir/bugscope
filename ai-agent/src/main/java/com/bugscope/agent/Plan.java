package com.bugscope.agent;

import java.util.List;

/** Yapay zekanin ilk cevabi: eksik testler ve denenecek yeni senaryolar. */
public record Plan(List<Gap> gaps, List<Scenario> scenarios, List<String> rejected) {
}
