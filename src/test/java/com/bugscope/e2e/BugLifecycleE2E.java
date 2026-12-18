package com.bugscope.e2e;

import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.support.ui.ExpectedConditions;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Ana is akisi uctan uca (dokuman 4.3):
 * tester hata acar -> developer uzerine alir, baslatir, cozer -> tester dogrular ve kapatir.
 * Her adim gercek tarayicida, gercek butonlara basilarak yapilir.
 */
class BugLifecycleE2E extends E2ETestBase {

    private static final String TITLE = "Fatura ekraninda PDF indirme butonu bos sayfa aciyor";

    @Test
    void hataAcilistanKapanisaKadarTumYasamDongusu() {
        // 1) Tester hata raporu acar
        loginSuccessfully("tester", "test123");
        String bugPath = createBugAsTester(TITLE,
                "Fatura detayindan PDF butonuna tiklayinca bos beyaz pencere aciliyor.");
        assertThat(byId("bug-title").getText()).endsWith(TITLE);
        assertThat(bugStatus()).isEqualTo("OPEN");
        assertThat(byId("bug-reporter").getText()).isEqualTo("tester");
        logout();

        // 2) Developer uzerine alir -> ASSIGNED
        loginSuccessfully("developer", "dev123");
        open(bugPath);
        click("assign-me-button");
        waitForStatus("ASSIGNED");
        assertThat(byId("bug-assignee").getText()).isEqualTo("developer");

        // 3) Developer calismaya baslar -> IN_PROGRESS
        changeStatus("IN_PROGRESS", "");
        waitForStatus("IN_PROGRESS");

        // 4) Developer cozer -> RESOLVED (cozum aciklamasi zorunlu)
        changeStatus("RESOLVED", "PDF olusturma servisindeki bos sablon duzeltildi");
        waitForStatus("RESOLVED");
        assertThat(byId("bug-resolution").getText()).contains("bos sablon duzeltildi");
        logout();

        // 5) Raporlayan tester dogrular -> VERIFIED, sonra kapatir -> CLOSED
        loginSuccessfully("tester", "test123");
        open(bugPath);
        changeStatus("VERIFIED", "Tekrar denendi, PDF iniyor");
        waitForStatus("VERIFIED");
        changeStatus("CLOSED", "");
        waitForStatus("CLOSED");

        // Kapali hatada tester'in yapabilecegi durum degisikligi kalmaz
        assertThat(byId("no-actions").getText()).contains("durum degisikligi yok");
        // Durum gecmisi tum adimlari gosterir: olusturma + 5 degisiklik
        assertThat(driver.findElements(By.cssSelector("#history-list > li"))).hasSize(6);
    }

    @Test
    void developerCozumAciklamasiYazmadanResolvedYapamaz() {
        loginSuccessfully("tester", "test123");
        String bugPath = createBugAsTester("Ayarlar menusunde dil tercihi korunmuyor",
                "Dil Ingilizce yapilip cikis yapilinca tekrar Turkceye donuyor.");
        logout();

        loginSuccessfully("developer", "dev123");
        open(bugPath);
        click("assign-me-button");
        waitForStatus("ASSIGNED");
        changeStatus("IN_PROGRESS", "");
        waitForStatus("IN_PROGRESS");

        changeStatus("RESOLVED", "");   // not bos -> kural ihlali

        // Is kurali hata sayfasi gosterilir, durum degismez
        assertThat(byId("error-message").getText()).contains("aciklama");
        open(bugPath);
        assertThat(bugStatus()).isEqualTo("IN_PROGRESS");
    }

    // ---- yardimcilar ----

    /** Demo projesinde yeni hata raporu acar, detay sayfasinin yolunu (/bugs/{id}) dondurur. */
    private String createBugAsTester(String title, String description) {
        open("/projects");
        driver.findElement(By.linkText("Demo Web Uygulamasi")).click();
        click("new-bug-button");

        type("bug-title", title);
        type("bug-description", description);
        type("bug-steps", "1. Uygulamaya gir\n2. Aciklamadaki adimlari uygula");
        type("bug-expected", "Beklenen davranis gorulur");
        type("bug-actual", "Aciklamadaki sorun olusur");
        selectValue("bug-severity", "HIGH");
        click("bug-submit");

        // Benzersiz baslik oldugu icin benzer hata uyarisi cikmamali, detay sayfasi acilmali
        wait.until(ExpectedConditions.urlMatches(".*/bugs/\\d+$"));
        return driver.getCurrentUrl().substring(url("").length());
    }

    private void changeStatus(String status, String note) {
        selectValue("status-select", status);
        type("status-note", note);
        click("status-submit");
    }

    private void waitForStatus(String status) {
        wait.withMessage(() -> "Durum " + status + " olmadi. Sayfa: " + driver.getCurrentUrl())
                .until(d -> exists("bug-status-text") && bugStatus().equals(status));
    }
}
