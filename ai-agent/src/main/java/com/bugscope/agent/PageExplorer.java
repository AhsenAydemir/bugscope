package com.bugscope.agent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Uygulamayi her rolle gezer ve "hangi sayfada hangi alan ve buton var" haritasini cikarir.
 * Yapay zeka senaryo yazarken bu haritadaki gercek id'leri kullanir.
 */
class PageExplorer {

    private static final int MAX_PAGES_PER_ROLE = 14;

    private final String baseUrl;
    private final Map<String, String> users;

    PageExplorer(String baseUrl, Map<String, String> users) {
        this.baseUrl = baseUrl;
        this.users = users;
    }

    String explore() {
        StringBuilder map = new StringBuilder();
        try (Browser browser = new Browser(baseUrl)) {
            map.append("## Giriş yapmadan\n");
            for (String path : List.of("/login", "/register")) {
                browser.open(path);
                append(map, browser);
            }
        }
        for (var user : users.entrySet()) {
            try (Browser browser = new Browser(baseUrl)) {
                browser.login(user.getKey(), user.getValue());
                map.append("## Kullanıcı: ").append(user.getKey()).append('\n');
                visitPages(browser, map);
            }
        }
        return map.toString();
    }

    /** Linkleri takip eder: ana sayfadan baslar, buldugu yeni sayfalari siraya ekler. */
    private void visitPages(Browser browser, StringBuilder map) {
        Set<String> seen = new LinkedHashSet<>(List.of("/"));
        Deque<String> queue = new ArrayDeque<>(seen);
        for (int count = 0; !queue.isEmpty() && count < MAX_PAGES_PER_ROLE; count++) {
            browser.open(queue.poll());
            append(map, browser);
            for (String link : browser.links()) {
                if (seen.add(link)) {
                    queue.add(link);
                }
            }
        }
    }

    private void append(StringBuilder map, Browser browser) {
        map.append("### ").append(browser.path()).append('\n');
        // Sol menu her sayfada ayni, tekrar tekrar yazma
        browser.elements().stream().filter(line -> !line.startsWith("#nav-") || browser.path().equals("/"))
                .forEach(line -> map.append(line).append('\n'));
    }
}
