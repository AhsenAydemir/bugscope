package com.bugscope.integration;

import com.bugscope.model.*;
import com.bugscope.repository.BugRepository;
import com.bugscope.repository.BugStatusHistoryRepository;
import com.bugscope.repository.ProjectRepository;
import com.bugscope.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tum integration testlerin ortak ayarlari.
 *
 * - @SpringBootTest: uygulamanin TAMAMI ayaga kalkar (controller, service, repository, guvenlik).
 *   Unit testlerdeki gibi sahte (mock) nesne yoktur.
 * - @AutoConfigureMockMvc: gercek HTTP sunucusu acmadan istek gonderip cevabi incelememizi saglar.
 *   Istek, Spring Security filtrelerinden de gecer.
 * - Veritabani: varsayilan profildeki H2 (hafizada). PostgreSQL'e dokunulmaz.
 * - @Transactional: her test bitince veritabanindaki degisiklikler geri alinir (rollback).
 *   Boylece testler birbirini etkilemez.
 *
 * DataInitializer'in ekledigi demo veriler (admin, developer, tester, "Demo Web Uygulamasi"
 * ve 4 ornek hata) her testte hazirdir.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
abstract class IntegrationTestBase {

    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected UserRepository userRepository;
    @Autowired
    protected ProjectRepository projectRepository;
    @Autowired
    protected BugRepository bugRepository;
    @Autowired
    protected BugStatusHistoryRepository historyRepository;
    @Autowired
    protected PasswordEncoder passwordEncoder;

    protected User findUser(String username) {
        return userRepository.findByUsername(username).orElseThrow();
    }

    protected Project demoProject() {
        return projectRepository.findAll().stream()
                .filter(p -> p.getName().equals("Demo Web Uygulamasi"))
                .findFirst().orElseThrow();
    }

    protected User createUser(String username, Role role) {
        return userRepository.save(new User(username, username + "@test.com",
                passwordEncoder.encode("sifre123"), username + " Test", role));
    }

    protected Bug createBug(Project project, User reporter, BugStatus status, Severity severity, String title) {
        Bug bug = new Bug();
        bug.setProject(project);
        bug.setReporter(reporter);
        bug.setStatus(status);
        bug.setSeverity(severity);
        bug.setTitle(title);
        bug.setDescription(title + " - test aciklamasi");
        bug.setStepsToReproduce("1. adim");
        bug.setExpectedResult("beklenen");
        bug.setActualResult("gerceklesen");
        return bugRepository.save(bug);
    }
}
