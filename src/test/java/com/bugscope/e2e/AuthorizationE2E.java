package com.bugscope.e2e;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Rol bazli yetki: kullanici sadece rolunun izin verdigi ekranlari gorebilir. */
class AuthorizationE2E extends E2ETestBase {

    @Test
    void girisYapmadanKorumaliSayfaAcilmazGirisSayfasinaYonlendirilir() {
        open("/projects");

        byId("login-form");
        assertThat(driver.getCurrentUrl()).contains("/login");
    }

    @Test
    void testerAdminSayfasinaGirinceErisimEngellenir() {
        loginSuccessfully("tester", "test123");

        // Menude admin linkleri gorunmez
        assertThat(exists("nav-admin-users")).isFalse();

        // Adres cubuguna elle yazsa bile erisim engellendi sayfasi gelir
        open("/admin/users");
        assertThat(byId("access-denied-message").isDisplayed()).isTrue();
    }

    @Test
    void adminKullaniciYonetimiSayfasiniAcabilir() {
        loginSuccessfully("admin", "admin123");

        click("nav-admin-users");

        assertThat(driver.getCurrentUrl()).endsWith("/admin/users");
        assertThat(driver.getPageSource()).contains("developer").contains("tester");
        assertThat(exists("access-denied-message")).isFalse();
    }
}
