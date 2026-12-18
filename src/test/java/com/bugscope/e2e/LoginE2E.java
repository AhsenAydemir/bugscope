package com.bugscope.e2e;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Giris / cikis / kayit akislari gercek tarayicida. */
class LoginE2E extends E2ETestBase {

    @Test
    void dogruSifreyleGirisYapilincaDashboardAcilir() {
        loginSuccessfully("tester", "test123");

        assertThat(driver.getCurrentUrl()).isEqualTo(url("/"));
        assertThat(byId("stat-total").getText()).isNotBlank();
    }

    @Test
    void yanlisSifredeHataMesajiGosterilirVeGirisYapilmaz() {
        login("tester", "yanlis-sifre");

        assertThat(byId("login-error").getText()).contains("hatali");
        assertThat(driver.getCurrentUrl()).contains("/login?error");
        assertThat(exists("nav-username")).isFalse();
    }

    @Test
    void cikisYapinceGirisSayfasinaDonulurVeKorumaliSayfaAcilmaz() {
        loginSuccessfully("developer", "dev123");

        logout();

        // Cikistan sonra korumali bir sayfa acilmaya calisilinca giris sayfasina yonlendirilir
        open("/bugs");
        byId("login-form");
        assertThat(driver.getCurrentUrl()).contains("/login");
    }

    @Test
    void yeniKullaniciKayitOlupGirisYapabilir() {
        String username = "e2e" + System.currentTimeMillis() % 1_000_000;

        open("/register");
        type("reg-username", username);
        type("reg-email", username + "@test.com");
        type("reg-fullname", "E2E Test Kullanicisi");
        type("reg-password", "sifre123");
        click("register-button");

        assertThat(byId("register-success").getText()).contains("Kayit basarili");

        loginSuccessfully(username, "sifre123");
        assertThat(byId("nav-username").getText()).isEqualTo(username);
    }
}
