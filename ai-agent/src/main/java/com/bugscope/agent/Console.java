package com.bugscope.agent;

import java.text.Normalizer;

/** Jenkins konsoluna yazar. Windows konsolunda bozulmasin diye Turkce harfleri sadelestirir. */
final class Console {

    private Console() {
    }

    static void print(String text) {
        System.out.println(toAscii(text));
    }

    static String toAscii(String text) {
        return Normalizer.normalize(text.replace('ı', 'i').replace("→", "->"), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^\\x20-\\x7E\\n]", "?");
    }
}
