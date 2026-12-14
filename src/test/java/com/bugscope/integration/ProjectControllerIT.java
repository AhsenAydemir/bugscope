package com.bugscope.integration;

import com.bugscope.model.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Proje erisimi: rol ve uyelik kurallari veritabanindaki project_members tablosuna gore isliyor mu?
 * Her testten once kimsenin uye olmadigi "Gizli Proje" eklenir.
 */
class ProjectControllerIT extends IntegrationTestBase {

    private Project hidden;

    @BeforeEach
    void setUp() {
        hidden = projectRepository.save(new Project("Gizli Proje", "Kimse uye degil"));
    }

    @Test
    @WithUserDetails("tester")
    void testerSadeceUyeOlduguProjeleriGorur() throws Exception {
        List<String> names = projectNames(mockMvc.perform(get("/projects"))
                .andExpect(status().isOk())
                .andExpect(view().name("projects/list"))
                .andReturn());

        assertThat(names).contains("Demo Web Uygulamasi").doesNotContain("Gizli Proje");
    }

    @Test
    @WithUserDetails("admin")
    void adminTumProjeleriGorur() throws Exception {
        List<String> names = projectNames(mockMvc.perform(get("/projects"))
                .andExpect(status().isOk())
                .andReturn());

        assertThat(names).contains("Demo Web Uygulamasi", "Gizli Proje");
        assertThat(names).hasSize((int) projectRepository.count());
    }

    @Test
    @WithUserDetails("developer")
    void uyeOlunmayanProjeyeErisilemez() throws Exception {
        mockMvc.perform(get("/projects/{id}", hidden.getId()))
                .andExpect(status().isForbidden())
                .andExpect(view().name("error/access-denied"));
        mockMvc.perform(get("/bugs").param("projectId", hidden.getId().toString()))
                .andExpect(status().isForbidden());

        // Uye oldugu proje ise acilir
        mockMvc.perform(get("/projects/{id}", demoProject().getId()))
                .andExpect(status().isOk())
                .andExpect(view().name("projects/detail"));
    }

    @SuppressWarnings("unchecked")
    private List<String> projectNames(MvcResult result) {
        List<Project> projects = (List<Project>) result.getModelAndView().getModel().get("projects");
        return projects.stream().map(Project::getName).toList();
    }
}
