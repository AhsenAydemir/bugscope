package com.bugscope.integration;

import com.bugscope.model.*;
import com.bugscope.service.DashboardService.Stats;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithUserDetails;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Rol bazli dashboard: sayilar veritabanindaki kayitlarla tutuyor mu?
 * Her testten once, tester ve developer'in uye OLMADIGI bir projeye baska bir tester'dan
 * KRITIK bir hata eklenir. Bu hatayi sadece ADMIN'in dashboard'u saymali.
 */
class DashboardControllerIT extends IntegrationTestBase {

    @BeforeEach
    void setUp() {
        User otherTester = createUser("tester3", Role.TESTER);
        Project other = new Project("Diger Proje", "tester ve developer uye degil");
        other.getMembers().add(otherTester);
        other = projectRepository.save(other);
        createBug(other, otherTester, BugStatus.OPEN, Severity.CRITICAL, "Diger projede kritik hata");
    }

    @Test
    @WithUserDetails("admin")
    void adminTumSistemiGorur() throws Exception {
        Stats stats = dashboardStats();

        assertThat(stats.total()).isEqualTo(bugRepository.count());
        assertThat(stats.byProject()).containsKeys("Demo Web Uygulamasi", "Diger Proje");
        long criticalActive = bugRepository.findAll().stream()
                .filter(b -> b.getSeverity() == Severity.CRITICAL)
                .filter(b -> b.getStatus() == BugStatus.OPEN || b.getStatus() == BugStatus.ASSIGNED
                        || b.getStatus() == BugStatus.IN_PROGRESS || b.getStatus() == BugStatus.REOPENED)
                .count();
        assertThat(stats.critical()).isEqualTo(criticalActive);
    }

    @Test
    @WithUserDetails("tester")
    void testerSadeceKendiRaporlariniGorur() throws Exception {
        long own = bugRepository.findByReporterOrderByCreatedAtDesc(findUser("tester")).size();

        String html = mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"))
                .andReturn().getResponse().getContentAsString();
        Stats stats = dashboardStats();

        assertThat(stats.total()).isEqualTo(own);
        assertThat(stats.byProject()).doesNotContainKey("Diger Proje");
        // Ekrandaki sayi da ayni olmali; developer performans paneli tester'a gosterilmez
        assertThat(html).contains("id=\"stat-total\">" + own + "<");
        assertThat(html).doesNotContain("developer-performance");
    }

    @Test
    @WithUserDetails("developer")
    void developerSadeceUyeOlduguProjelerinHatalariniGorur() throws Exception {
        long demoBugs = bugRepository.findByProjectOrderByCreatedAtDesc(demoProject()).size();

        Stats stats = dashboardStats();

        assertThat(stats.total()).isEqualTo(demoBugs);
        assertThat(stats.byProject()).containsOnlyKeys("Demo Web Uygulamasi");
        assertThat(stats.developers()).extracting(s -> s.username()).contains("developer");
    }

    private Stats dashboardStats() throws Exception {
        return (Stats) mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andReturn().getModelAndView().getModel().get("stats");
    }
}
