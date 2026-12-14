package com.bugscope.integration;

import com.bugscope.model.Role;
import com.bugscope.model.User;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithUserDetails;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Yonetim sayfalari: URL kurali (SecurityConfig: /admin/** sadece ADMIN) ve admin islemlerinin
 * veritabanina yansimasi.
 */
class AdminControllerIT extends IntegrationTestBase {

    @Test
    void testerVeDeveloperAdminSayfalarinaGiremez() throws Exception {
        String[][] users = {{"tester", "TESTER"}, {"developer", "DEVELOPER"}};
        for (String[] u : users) {
            mockMvc.perform(get("/admin/users").with(user(u[0]).roles(u[1])))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/admin/projects").with(user(u[0]).roles(u[1])))
                    .andExpect(status().isForbidden());
            // POST ile de deneyip proje acamaz
            mockMvc.perform(post("/admin/projects").with(user(u[0]).roles(u[1])).with(csrf())
                            .param("name", "Yetkisiz Proje"))
                    .andExpect(status().isForbidden());
        }
        assertThat(projectRepository.existsByNameIgnoreCase("Yetkisiz Proje")).isFalse();
    }

    @Test
    @WithUserDetails("admin")
    void adminKullaniciListesiniGorur() throws Exception {
        mockMvc.perform(get("/admin/users"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/users"))
                .andExpect(model().attribute("users",
                        org.hamcrest.Matchers.hasSize((int) userRepository.count())));
    }

    @Test
    @WithUserDetails("admin")
    void adminProjeAcincaVeritabaninaKaydedilir() throws Exception {
        mockMvc.perform(post("/admin/projects").with(csrf())
                        .param("name", "Mobil Uygulama")
                        .param("description", "Yeni test projesi"))
                .andExpect(redirectedUrl("/admin/projects"));

        assertThat(projectRepository.existsByNameIgnoreCase("Mobil Uygulama")).isTrue();

        // Ayni isimle ikinci proje acilamaz: kayit sayisi degismez, hata mesaji gosterilir
        long count = projectRepository.count();
        mockMvc.perform(post("/admin/projects").with(csrf()).param("name", "mobil uygulama"))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("errorMessage"));
        assertThat(projectRepository.count()).isEqualTo(count);
    }

    @Test
    @WithUserDetails("admin")
    void adminKullanicininRolunuDegistirir() throws Exception {
        User u = createUser("rolu-degisecek", Role.TESTER);

        mockMvc.perform(post("/admin/users/{id}/role", u.getId()).with(csrf())
                        .param("role", "DEVELOPER"))
                .andExpect(redirectedUrl("/admin/users"));

        assertThat(userRepository.findById(u.getId()).orElseThrow().getRole()).isEqualTo(Role.DEVELOPER);
    }
}
