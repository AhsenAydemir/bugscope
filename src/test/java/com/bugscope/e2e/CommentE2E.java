package com.bugscope.e2e;

import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.support.ui.ExpectedConditions;

import static org.assertj.core.api.Assertions.assertThat;

/** Hata detay sayfasinda yorum yazma: yorum, yazarinin adiyla listelenir (kural K28). */
class CommentE2E extends E2ETestBase {

    private static final String DEMO_BUG = "Sifre sifirlama e-postasi gelmiyor";

    @Test
    void eklenenYorumHataSayfasindaYazarininAdiylaGorunur() {
        String question = "Hangi e-posta adresiyle denediniz?";
        String answer = "Hem Gmail hem Outlook ile denedim.";

        // 1) Developer yorum yazar
        loginSuccessfully("developer", "dev123");
        openDemoBug();
        addComment(question);
        assertThat(authorOf(question)).isEqualTo("developer");
        logout();

        // 2) Hatayi raporlayan tester bu yorumu gorur ve cevap yazar
        loginSuccessfully("tester", "test123");
        openDemoBug();
        assertThat(authorOf(question)).isEqualTo("developer");
        addComment(answer);
        assertThat(authorOf(answer)).isEqualTo("tester");
    }

    // ---- yardimcilar ----

    private void openDemoBug() {
        open("/bugs");
        driver.findElement(By.linkText(DEMO_BUG)).click();
        byId("comment-form");
    }

    private void addComment(String text) {
        type("comment-content", text);
        click("comment-submit");
    }

    /** Yorum listesinde bu metni iceren yorumu bekler, yazarinin adini dondurur. */
    private String authorOf(String text) {
        By author = By.xpath("//ul[@id='comment-list']/li[.//div[@class='c-body' and text()='" + text + "']]//strong");
        return wait.until(ExpectedConditions.visibilityOfElementLocated(author)).getText();
    }
}
