package com.bugscope.agent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bazi kurallar sadece hata belli bir durumdayken gecerlidir (kurallar.md icinde "[ön koşul: CLOSED]").
 * Hata o durumda degilse kural denenmemis demektir; "kural bozuk" denemez.
 */
class Preconditions {

    private static final Pattern PRECONDITION = Pattern.compile("(?m)^- (K\\d+):.*\\[ön koşul: ([A-Z_]+)]");
    private static final String STATUS_ELEMENT = "bug-status-text";

    private final Map<String, String> statusByRule = new HashMap<>();

    Preconditions(String rules) {
        Matcher matcher = PRECONDITION.matcher(rules);
        while (matcher.find()) {
            statusByRule.put(matcher.group(1), matcher.group(2));
        }
    }

    /** Kuralin istedigi hata durumu; on kosul yoksa null. */
    String requiredStatus(String rule) {
        return statusByRule.get(rule);
    }

    /** Senaryo, kurali denemeden once hatanin istenen durumda oldugunu kontrol ediyor mu? */
    boolean isVerifiedIn(Scenario scenario) {
        if (requiredStatus(scenario.rule()) == null) {
            return true;
        }
        int preparation = preparationIndex(scenario);
        return preparation >= 0 && scenario.steps().stream().skip(preparation + 1).anyMatch(s -> s.action().isCheck());
    }

    /** Bu adim on kosulu mu kontrol ediyor? Sonraki durum kontrolleri kuralin kendisini dener. */
    boolean isPreparation(Scenario scenario, int index) {
        return index == preparationIndex(scenario);
    }

    /** Hatanin istenen durumda oldugunu soran ilk adim; yoksa -1. */
    private int preparationIndex(Scenario scenario) {
        String status = requiredStatus(scenario.rule());
        List<Step> steps = scenario.steps();
        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            if (step.action() == Step.Action.METIN_ICERIR && STATUS_ELEMENT.equals(step.target())
                    && step.value().equals(status)) {
                return i;
            }
        }
        return -1;
    }
}
