package com.bugscope.e2e;

import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.support.ui.ExpectedConditions;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Hata raporu formu: benzer hata uyarisi (dokuman 4.1) ve eksik form kontrolu.
 * Demo veride "Kullanici giris ekraninda yanlis sifre girildiginde hata olusuyor" kaydi vardir.
 */
class SimilarBugE2E extends E2ETestBase {

    @Test
    void benzerBaslikGirilinceUyariCikarVeYineDeKaydetIleKaydedilir() {
        loginSuccessfully("tester", "test123");
        openNewBugForm();
        fillForm("Giris ekraninda yanlis sifre girilince hata sayfasi geliyor");
        click("bug-submit");

        // 1) Kayit yapilmaz, benzer hata listesi gosterilir
        assertThat(byId("similar-warning").getText()).contains("Benzer hata kayıtları bulundu");
        assertThat(byId("similar-list").getText()).contains("yanlis sifre");
        assertThat(driver.getCurrentUrl()).doesNotContainPattern("/bugs/\\d+$");

        // 2) Kullanici "farkli bir hata, yine de kaydet" kutusunu isaretleyip tekrar gonderir
        click("confirm-similar");
        click("bug-submit");

        wait.until(ExpectedConditions.urlMatches(".*/bugs/\\d+$"));
        assertThat(bugStatus()).isEqualTo("OPEN");
        assertThat(byId("bug-title").getText()).contains("hata sayfasi geliyor");
    }

    @Test
    void eksikFormGonderilinceAlanHatalariGosterilirVeKayitOlusmaz() {
        loginSuccessfully("tester", "test123");
        openNewBugForm();

        click("bug-submit");   // tamamen bos form

        assertThat(byId("title-error").getText()).isNotBlank();
        assertThat(byId("description-error").getText()).isNotBlank();
        assertThat(byId("severity-error").getText()).isNotBlank();
        assertThat(driver.getCurrentUrl()).doesNotContainPattern("/bugs/\\d+$");
    }

    private void openNewBugForm() {
        open("/projects");
        driver.findElement(By.linkText("Demo Web Uygulamasi")).click();
        click("new-bug-button");
        byId("bug-form");
    }

    private void fillForm(String title) {
        type("bug-title", title);
        type("bug-description", "Yanlis sifre ile giris denenince 500 hata sayfasi aciliyor.");
        type("bug-steps", "1. Giris sayfasini ac\n2. Yanlis sifre gir");
        type("bug-expected", "Kullanici adi veya sifre hatali mesaji");
        type("bug-actual", "500 hata sayfasi");
        selectValue("bug-severity", "MEDIUM");
    }
}
