package com.bugscope.agent;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;

/** Yapay zekanin yazdigi senaryoya korlemesine guvenilmez: once burada kontrol edilir. */
class ScenarioValidator {

    static final int MAX_STEPS = 30;

    private final Set<String> knownRules;
    private final Collection<String> knownUsers;
    private final Preconditions preconditions;

    ScenarioValidator(Set<String> knownRules, Collection<String> knownUsers, Preconditions preconditions) {
        this.knownRules = knownRules;
        this.knownUsers = knownUsers;
        this.preconditions = preconditions;
    }

    /** Sorun varsa aciklamasini, yoksa bos dondurur. */
    Optional<String> findProblem(Scenario scenario) {
        if (!knownRules.contains(scenario.rule())) {
            return Optional.of("Kural listesinde olmayan kural: " + scenario.rule());
        }
        if (scenario.steps().isEmpty() || scenario.steps().size() > MAX_STEPS) {
            return Optional.of("Adım sayısı 1-" + MAX_STEPS + " arasında olmalı");
        }
        if (scenario.steps().stream().noneMatch(s -> s.action().isCheck())) {
            return Optional.of("Senaryoda hiç kontrol adımı yok");
        }
        if (!preconditions.isVerifiedIn(scenario)) {
            return Optional.of("Kural denenmeden önce hatanın " + preconditions.requiredStatus(scenario.rule())
                    + " durumunda olduğu kontrol edilmemiş");
        }
        return scenario.steps().stream().map(this::findProblem).flatMap(Optional::stream).findFirst();
    }

    private Optional<String> findProblem(Step step) {
        return switch (step.action()) {
            case CIKIS -> Optional.empty();
            case GIRIS -> knownUsers.contains(step.value()) ? Optional.empty()
                    : Optional.of("Bilinmeyen kullanıcı: " + step.value());
            case SAYFA_AC -> step.value().matches("/(?!/)[A-Za-z0-9/?=&_.-]*") ? Optional.empty()
                    : Optional.of("Sadece uygulama içi adres açılabilir: " + step.value());
            case TIKLA, GORUNUR, GORUNMEZ, YAZ -> requireTarget(step);
            case SAYFADA_YAZAR, SAYFADA_YAZMAZ -> requireValue(step);
            case SEC, METIN_ICERIR, SECENEK_VAR, SECENEK_YOK -> requireTarget(step).or(() -> requireValue(step));
        };
    }

    private static Optional<String> requireTarget(Step step) {
        return step.target().isBlank() ? Optional.of(step.action() + " adımında hedef yok") : Optional.empty();
    }

    private static Optional<String> requireValue(Step step) {
        return step.value().isBlank() ? Optional.of(step.action() + " adımında değer yok") : Optional.empty();
    }
}
