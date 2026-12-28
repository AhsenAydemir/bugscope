package com.bugscope.agent;

import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.FluentWait;
import org.openqa.selenium.support.ui.Select;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Senaryoyu gercek tarayicida adim adim calistirir.
 * "Gecti / kaldi" kararini yapay zeka degil, buradaki kontroller verir.
 */
class ScenarioRunner {

    private static final Duration WAIT = Duration.ofSeconds(8);

    private final AppServer app;
    private final Map<String, String> users;
    private final Preconditions preconditions;

    ScenarioRunner(AppServer app, Map<String, String> users, Preconditions preconditions) {
        this.app = app;
        this.users = users;
        this.preconditions = preconditions;
    }

    /** Uygulamayi temiz veriyle acar, senaryoyu calistirir. */
    RunResult run(Scenario scenario) {
        try {
            app.restart();
        } catch (IOException e) {
            throw new IllegalStateException(e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Uygulama açılırken bekleme kesildi", e);
        }
        try (Browser browser = new Browser(app.url())) {
            RunResult result = runSteps(browser, scenario);
            return result.withScreenshot(browser.screenshot());
        }
    }

    private RunResult runSteps(Browser browser, Scenario scenario) {
        List<Step> steps = scenario.steps();
        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            try {
                if (step.action().isCheck()) {
                    if (!waitUntil(() -> check(browser, step))) {
                        if (preconditions.isPreparation(scenario, i)) {
                            // Hata kuralin istedigi duruma gelmemis: kural hic denenmedi, bozuk sayilmaz
                            return new RunResult(RunResult.Status.STEP_ERROR, i + 1,
                                    "Hazırlık tamamlanmadı, hata " + step.value() + " durumunda değil", browser.describePage());
                        }
                        return new RunResult(RunResult.Status.CHECK_FAILED, i + 1,
                                "Beklenen olmadı: " + step.describe(), browser.describePage());
                    }
                } else {
                    perform(browser, step);
                }
            } catch (WebDriverException e) {
                return new RunResult(RunResult.Status.STEP_ERROR, i + 1,
                        "Adım yapılamadı: " + step.describe() + " (" + shortMessage(e) + ")", describeSafely(browser));
            }
        }
        return RunResult.passed();
    }

    private void perform(Browser browser, Step step) {
        switch (step.action()) {
            case GIRIS -> browser.login(step.value(), users.get(step.value()));
            case CIKIS -> onceVisible(browser, "logout-button", () -> browser.click("logout-button"));
            case SAYFA_AC -> browser.open(step.value());
            case YAZ -> onceVisible(browser, step.target(), () -> browser.type(step.target(), step.value()));
            case SEC -> onceVisible(browser, step.target(),
                    () -> new Select(browser.find(step.target())).selectByValue(step.value()));
            case TIKLA -> onceVisible(browser, step.target(), () -> browser.click(step.target()));
            default -> throw new IllegalStateException("Kontrol adımı burada çalışmaz: " + step.action());
        }
    }

    private boolean check(Browser browser, Step step) {
        String target = step.target();
        String value = step.value();
        return switch (step.action()) {
            case GORUNUR -> browser.isVisible(target);
            case GORUNMEZ -> !browser.isVisible(target);
            case METIN_ICERIR -> contains(browser.find(target).getDomProperty("textContent"), value);
            case SAYFADA_YAZAR -> contains(browser.pageText(), value);
            case SAYFADA_YAZMAZ -> !contains(browser.pageText(), value);
            case SECENEK_VAR -> hasOption(browser, target, value);
            // Liste hic yoksa secenek de yoktur
            case SECENEK_YOK -> !browser.isVisible(target) || !hasOption(browser, target, value);
            default -> throw new IllegalStateException("İşlem adımı kontrol değildir: " + step.action());
        };
    }

    private static boolean contains(String text, String expected) {
        return text != null && text.contains(expected);
    }

    private static boolean hasOption(Browser browser, String id, String value) {
        return new Select(browser.find(id)).getOptions().stream()
                .map(WebElement::getText).anyMatch(value::equals)
                || new Select(browser.find(id)).getOptions().stream()
                .map(o -> o.getDomAttribute("value")).anyMatch(value::equals);
    }

    private static void onceVisible(Browser browser, String id, Runnable action) {
        if (!waitUntil(() -> browser.isVisible(id))) {
            throw new NoSuchElementException("sayfada #" + id + " görünmüyor");
        }
        action.run();
    }

    /** Kosul saglanana kadar bekler (en fazla 8 sn). Sayfa o sirada yenileniyorsa tekrar dener. */
    private static boolean waitUntil(BooleanSupplier condition) {
        try {
            new FluentWait<>(condition).withTimeout(WAIT).pollingEvery(Duration.ofMillis(200))
                    .ignoring(NoSuchElementException.class, StaleElementReferenceException.class)
                    .until(BooleanSupplier::getAsBoolean);
            return true;
        } catch (TimeoutException e) {
            return false;
        }
    }

    private static String shortMessage(WebDriverException e) {
        String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return message.lines().findFirst().orElse("");
    }

    private static String describeSafely(Browser browser) {
        try {
            return browser.describePage();
        } catch (WebDriverException e) {
            return "Sayfa okunamadı";
        }
    }
}
