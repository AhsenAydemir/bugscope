package com.bugscope.e2e;

import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Hata listesindeki dort filtre: metin, proje, durum, onem derecesi (kural K17).
 * Her filtrede hem uyan hatanin listede kaldigi hem uymayanin listeden kalktigi kontrol edilir.
 */
class BugFilterE2E extends E2ETestBase {

    private static final String OTHER_PROJECT = "Filtre Test Projesi";

    // Diger projede acilan hata: OPEN, LOW
    private static final String OTHER_BUG = "Yazici ciktisinda sutunlar kesiliyor";
    // Demo projedeki hazir hatalar
    private static final String RESOLVED_LOW_BUG = "Bos form gonderilince bilgi mesaji gosterilmiyor";
    private static final String IN_PROGRESS_CRITICAL_BUG = "Yetkisiz kullanici yonetici sayfasina erisebiliyor";

    @Test
    void hataListesiMetinProjeDurumVeOnemDerecesineGoreFiltrelenir() {
        // Proje filtresini denemek icin ikinci bir proje ve icinde bir hata gerekir
        loginSuccessfully("admin", "admin123");
        createProject(OTHER_PROJECT);
        createBug(OTHER_PROJECT, OTHER_BUG, "Raporu yazdirinca sagdaki sutunlar kagida sigmiyor.", "LOW");

        // 1) Metin
        openBugList();
        type("filter-q", "sutunlar");
        assertThat(filteredTitles()).containsExactly(OTHER_BUG);

        // 2) Proje
        openBugList();
        selectProject(OTHER_PROJECT);
        assertThat(filteredTitles()).containsExactly(OTHER_BUG);

        openBugList();
        selectProject(DEMO_PROJECT);
        assertThat(filteredTitles()).contains(RESOLVED_LOW_BUG, IN_PROGRESS_CRITICAL_BUG).doesNotContain(OTHER_BUG);

        // 3) Durum
        openBugList();
        selectValue("filter-status", "RESOLVED");
        assertThat(filteredTitles()).contains(RESOLVED_LOW_BUG).doesNotContain(OTHER_BUG, IN_PROGRESS_CRITICAL_BUG);

        // 4) Onem derecesi
        openBugList();
        selectValue("filter-severity", "LOW");
        assertThat(filteredTitles()).contains(RESOLVED_LOW_BUG, OTHER_BUG).doesNotContain(IN_PROGRESS_CRITICAL_BUG);

        // 5) Iki filtre birlikte: diger projede CRITICAL hata yok, liste bos kalir
        openBugList();
        selectProject(OTHER_PROJECT);
        selectValue("filter-severity", "CRITICAL");
        assertThat(filteredTitles()).isEmpty();
        assertThat(byId("no-bugs").getText()).contains("Filtreye uyan kayıt bulunamadı");
    }

    // ---- yardimcilar ----

    private void createProject(String name) {
        open("/admin/projects");
        type("project-name-input", name);
        type("project-description-input", "Filtre testi icin acildi");
        click("project-submit");
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.tagName("main"), name));
    }

    /** Listeyi filtresiz acar: adreste "?" yoktur. */
    private void openBugList() {
        open("/bugs");
    }

    private void selectProject(String name) {
        new Select(byId("filter-project")).selectByVisibleText(name);
    }

    /** "Filtrele"ye basar, yeni sayfayi bekler ve listedeki hata basliklarini dondurur. */
    private List<String> filteredTitles() {
        click("filter-submit");
        wait.until(ExpectedConditions.urlContains("/bugs?"));
        byId("bug-count");   // tablonun altindaki sayac geldiyse tablo da yuklenmistir
        return driver.findElements(By.cssSelector("#bug-table a[id^='bug-link-']")).stream()
                .map(WebElement::getText).toList();
    }
}
