package com.bugscope.integration;

import com.bugscope.model.Role;
import com.bugscope.model.User;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Giris ve kayit: Spring Security + UserDetailsService + BCrypt + veritabani birlikte.
 */
class AuthControllerIT extends IntegrationTestBase {

    @Test
    void dogruSifreyleGirisYapilirVeDashboardaYonlendirilir() throws Exception {
        mockMvc.perform(formLogin("/login").user("tester").password("test123"))
                .andExpect(authenticated().withUsername("tester").withRoles("TESTER"))
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void yanlisSifreReddedilir() throws Exception {
        mockMvc.perform(formLogin("/login").user("tester").password("yanlis-sifre"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void kayitOlanKullaniciVeritabaninaTesterOlarakSifreliYazilir() throws Exception {
        mockMvc.perform(post("/register").with(csrf())
                        .param("username", "yeniuye")
                        .param("email", "yeniuye@test.com")
                        .param("fullName", "Yeni Uye")
                        .param("password", "gizli123"))
                .andExpect(redirectedUrl("/login?registered"));

        User saved = userRepository.findByUsername("yeniuye").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.TESTER);
        assertThat(saved.getPassword()).isNotEqualTo("gizli123");           // duz metin saklanmaz
        assertThat(passwordEncoder.matches("gizli123", saved.getPassword())).isTrue(); // BCrypt

        // Yeni kullanici hemen giris yapabilmeli
        mockMvc.perform(formLogin("/login").user("yeniuye").password("gizli123"))
                .andExpect(authenticated().withUsername("yeniuye"));
    }

    @Test
    void girisYapmadanKorumaliSayfalaraErisilemez() throws Exception {
        for (String url : new String[]{"/", "/bugs", "/projects", "/admin/users"}) {
            mockMvc.perform(get(url))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/login"));
        }
    }
}
