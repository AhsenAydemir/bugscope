package com.bugscope.integration;

import com.bugscope.model.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithUserDetails;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Hata raporu akisi: form -> controller -> BugService/BugWorkflow -> H2 -> cevap.
 * @WithUserDetails: kullanici gercek UserDetailsService ile veritabanindan yuklenir.
 */
class BugControllerIT extends IntegrationTestBase {

    @Test
    @WithUserDetails("tester")
    void testerFormdanHataAcincaVeritabaninaOpenOlarakKaydedilir() throws Exception {
        Project project = demoProject();
        long before = bugRepository.count();

        mockMvc.perform(post("/projects/{id}/bugs", project.getId()).with(csrf())
                        .param("title", "Rapor ekraninda PDF indirme butonu calismiyor")
                        .param("description", "PDF indir butonuna basinca hicbir sey olmuyor.")
                        .param("stepsToReproduce", "1. Raporlar\n2. PDF indir")
                        .param("expectedResult", "PDF dosyasi iner")
                        .param("actualResult", "Hicbir sey olmuyor")
                        .param("severity", "HIGH")
                        .param("confirmSimilar", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/bugs/*"));

        assertThat(bugRepository.count()).isEqualTo(before + 1);
        Bug saved = bugRepository.findByReporterOrderByCreatedAtDesc(findUser("tester")).stream()
                .filter(b -> b.getTitle().startsWith("Rapor ekraninda PDF"))
                .findFirst().orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(BugStatus.OPEN);
        assertThat(saved.getSeverity()).isEqualTo(Severity.HIGH);
        assertThat(saved.getReporter().getUsername()).isEqualTo("tester");
        // Olusturma da gecmis tablosuna yazilir
        List<BugStatusHistory> history = historyRepository.findByBugOrderByChangedAtAsc(saved);
        assertThat(history).hasSize(1);
        assertThat(history.get(0).getToStatus()).isEqualTo(BugStatus.OPEN);
    }

    @Test
    @WithUserDetails("tester")
    void eksikFormKaydedilmezVeHataMesajiGosterilir() throws Exception {
        long before = bugRepository.count();

        mockMvc.perform(post("/projects/{id}/bugs", demoProject().getId()).with(csrf())
                        .param("title", "")
                        .param("description", "kisa"))
                .andExpect(status().isOk())
                .andExpect(view().name("bugs/new"))
                .andExpect(model().attributeHasFieldErrors("form",
                        "title", "description", "stepsToReproduce", "severity"));

        assertThat(bugRepository.count()).isEqualTo(before);
    }

    @Test
    @WithUserDetails("developer")
    void developerUzerineAlipBaslatincaDurumVeGecmisVeritabaninaYazilir() throws Exception {
        Bug bug = createBug(demoProject(), findUser("tester"), BugStatus.OPEN, Severity.MEDIUM,
                "Profil fotografi yuklenemiyor");

        mockMvc.perform(post("/bugs/{id}/assign", bug.getId()).with(csrf()))
                .andExpect(redirectedUrl("/bugs/" + bug.getId()));
        mockMvc.perform(post("/bugs/{id}/status", bug.getId()).with(csrf())
                        .param("status", "IN_PROGRESS"))
                .andExpect(redirectedUrl("/bugs/" + bug.getId()));

        Bug updated = bugRepository.findById(bug.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(BugStatus.IN_PROGRESS);
        assertThat(updated.getAssignee().getUsername()).isEqualTo("developer");

        List<BugStatusHistory> history = historyRepository.findByBugOrderByChangedAtAsc(updated);
        assertThat(history).extracting(BugStatusHistory::getToStatus)
                .containsExactly(BugStatus.ASSIGNED, BugStatus.IN_PROGRESS);
        assertThat(history).allMatch(h -> h.getChangedBy().getUsername().equals("developer"));
    }

    @Test
    @WithUserDetails("developer")
    void kuralDisiDurumGecisiReddedilirVeVeritabaniDegismez() throws Exception {
        Bug bug = createBug(demoProject(), findUser("tester"), BugStatus.OPEN, Severity.LOW,
                "Arama kutusu bos sonuc donuyor");

        // OPEN -> RESOLVED yasak (once atanip baslanmali)
        mockMvc.perform(post("/bugs/{id}/status", bug.getId()).with(csrf())
                        .param("status", "RESOLVED").param("note", "cozuldu"))
                .andExpect(status().isBadRequest())
                .andExpect(view().name("error/business"));

        assertThat(bugRepository.findById(bug.getId()).orElseThrow().getStatus()).isEqualTo(BugStatus.OPEN);
        assertThat(historyRepository.findByBugOrderByChangedAtAsc(bug)).isEmpty();
    }

    @Test
    @WithUserDetails("tester")
    void testerHatayiReddedemez() throws Exception {
        Bug bug = createBug(demoProject(), findUser("tester"), BugStatus.OPEN, Severity.LOW,
                "Menu mobilde kayiyor");

        // REJECTED sadece DEVELOPER/ADMIN yapabilir -> 403 erisim engellendi sayfasi
        mockMvc.perform(post("/bugs/{id}/status", bug.getId()).with(csrf())
                        .param("status", "REJECTED"))
                .andExpect(status().isForbidden())
                .andExpect(view().name("error/access-denied"));

        assertThat(bugRepository.findById(bug.getId()).orElseThrow().getStatus()).isEqualTo(BugStatus.OPEN);
    }

    @Test
    @WithUserDetails("tester")
    void testerBaskaTesterinRaporunuAcamaz() throws Exception {
        Project project = demoProject();
        User other = createUser("tester2", Role.TESTER);
        project.getMembers().add(other);
        projectRepository.save(project);
        Bug othersBug = createBug(project, other, BugStatus.OPEN, Severity.HIGH, "Baska tester'in raporu");

        mockMvc.perform(get("/bugs/{id}", othersBug.getId()))
                .andExpect(status().isForbidden())
                .andExpect(view().name("error/access-denied"));

        // Kendi raporunu ise acabilir
        Bug ownBug = createBug(project, findUser("tester"), BugStatus.OPEN, Severity.HIGH, "Kendi raporum");
        mockMvc.perform(get("/bugs/{id}", ownBug.getId()))
                .andExpect(status().isOk())
                .andExpect(view().name("bugs/detail"));
    }
}
