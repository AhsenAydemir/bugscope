package com.bugscope.e2e;

import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;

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
        String bugPath = createBug(DEMO_PROJECT, TITLE,
                "Fatura detayindan PDF butonuna tiklayinca bos beyaz pencere aciliyor.", "HIGH");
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
        assertThat(byId("no-actions").getText()).contains("durum değişikliği yok");
        // Durum gecmisi tum adimlari gosterir: olusturma + 5 degisiklik
        assertThat(driver.findElements(By.cssSelector("#history-list > li"))).hasSize(6);
    }

    @Test
    void developerCozumAciklamasiYazmadanResolvedYapamaz() {
        loginSuccessfully("tester", "test123");
        String bugPath = createBug(DEMO_PROJECT, "Ayarlar menusunde dil tercihi korunmuyor",
                "Dil Ingilizce yapilip cikis yapilinca tekrar Turkceye donuyor.", "HIGH");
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

    @Test
    void developerHatayiReddederVeReddedilenHataninDurumuArtikDegistirilemez() {
        loginSuccessfully("tester", "test123");
        String bugPath = createBug(DEMO_PROJECT, "Takvimde pazar gunleri mavi gorunuyor",
                "Haftalik takvimde pazar sutunu diger gunlerden farkli renkte.", "LOW");
        logout();

        // Developer hatayi uzerine alir, sonra reddeder -> REJECTED
        // (Once atanir: yoksa kilit, "atanmamis hata IN_PROGRESS olamaz" kuralindan da gelebilir)
        loginSuccessfully("developer", "dev123");
        open(bugPath);
        click("assign-me-button");
        waitForStatus("ASSIGNED");
        changeStatus("REJECTED", "Hata degil, tasarim boyle");
        waitForStatus("REJECTED");
        assertThat(byId("history-list").getText()).contains("Hata degil, tasarim boyle");
        assertStatusIsLocked();
        logout();

        // En yetkili kullanici olan admin de durumu degistiremez
        loginSuccessfully("admin", "admin123");
        open(bugPath);
        assertThat(bugStatus()).isEqualTo("REJECTED");
        assertStatusIsLocked();
    }

    // ---- yardimcilar ----

    /** Durum degistirme formu yoktur, yerine "degisiklik yok" yazisi gorunur. */
    private void assertStatusIsLocked() {
        assertThat(byId("no-actions").getText()).contains("durum değişikliği yok");
        assertThat(exists("status-form")).isFalse();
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
