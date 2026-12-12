package com.bugscope.service;

import com.bugscope.model.Bug;
import com.bugscope.model.Project;
import com.bugscope.repository.BugRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Akilli benzer hata tespiti (dokuman 4.1) - ilk asama: anahtar kelime benzerligi.
 *
 * Adimlar:
 * 1. Metni kucuk harfe cevir, Turkce karakterleri sadelestir (s, c, g, i, o, u).
 * 2. Kelimelere bol, "ve, bir, ile" gibi anlamsiz kelimeleri at.
 * 3. Her kelimenin ilk 4 harfini kok kabul et (girildiginde, girince -> "giri").
 * 4. Esanlamlilari ayni koke indir (login -> giri, parola -> sifr).
 * 5. Iki kelime kumesinin Jaccard benzerligi = ortak / toplam. Esik degerini gecenler "benzer".
 */
@Service
@RequiredArgsConstructor
public class SimilarBugService {

    static final double THRESHOLD = 0.30;
    private static final int ROOT_LENGTH = 4;
    private static final int MAX_RESULTS = 5;

    private static final Set<String> STOP_WORDS = Set.of(
            "ve", "ile", "bir", "bu", "su", "icin", "da", "de", "ki", "mi", "olan", "gibi", "ama",
            "daha", "en", "cok", "ise", "sonra", "zaman", "her", "hic", "the", "and", "when", "with");

    /** Esanlamli kokler: soldaki kok, sagdakine donusturulur. */
    private static final Map<String, String> SYNONYMS = Map.ofEntries(
            Map.entry("logi", "giri"), Map.entry("sign", "giri"),
            Map.entry("paro", "sifr"), Map.entry("pass", "sifr"),
            Map.entry("sayf", "ekra"), Map.entry("page", "ekra"),
            Map.entry("yanl", "hata"), Map.entry("coku", "hata"), Map.entry("erro", "hata"),
            Map.entry("cras", "hata"), Map.entry("bug", "hata"),
            Map.entry("user", "kull"), Map.entry("kayd", "kayi"));

    private final BugRepository bugRepository;

    /** Ayni projedeki benzer hatalari, en benzerden baslayarak dondurur. */
    public List<Bug> findSimilar(Project project, String title, String description) {
        Set<String> newKeywords = keywords(title + " " + description);
        if (newKeywords.isEmpty()) {
            return List.of();
        }
        record Scored(Bug bug, double score) {
        }
        return bugRepository.findByProjectOrderByCreatedAtDesc(project).stream()
                .map(b -> new Scored(b, similarity(newKeywords, keywords(b.getTitle() + " " + b.getDescription()))))
                .filter(s -> s.score() >= THRESHOLD)
                .sorted(Comparator.comparingDouble(Scored::score).reversed())
                .limit(MAX_RESULTS)
                .map(Scored::bug)
                .toList();
    }

    static Set<String> keywords(String text) {
        Set<String> result = new HashSet<>();
        if (text == null) {
            return result;
        }
        String normalized = text.toLowerCase(Locale.forLanguageTag("tr"))
                .replace('ç', 'c').replace('ğ', 'g').replace('ı', 'i')
                .replace('ö', 'o').replace('ş', 's').replace('ü', 'u');
        for (String word : normalized.split("[^a-z0-9]+")) {
            if (word.length() < 3 || STOP_WORDS.contains(word)) {
                continue;
            }
            String root = word.length() > ROOT_LENGTH ? word.substring(0, ROOT_LENGTH) : word;
            result.add(SYNONYMS.getOrDefault(root, root));
        }
        return result;
    }

    /** Jaccard benzerligi: 0 (hic ortak yok) ile 1 (ayni) arasi. */
    static double similarity(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        Set<String> common = new HashSet<>(a);
        common.retainAll(b);
        Set<String> all = new HashSet<>(a);
        all.addAll(b);
        return (double) common.size() / all.size();
    }
}
