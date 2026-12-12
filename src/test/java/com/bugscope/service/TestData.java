package com.bugscope.service;

import com.bugscope.model.*;

/** Testlerde tekrar tekrar kullanilan ornek nesneler. */
final class TestData {

    private TestData() {
    }

    static User user(long id, Role role) {
        User u = new User(role.name().toLowerCase() + id, role.name().toLowerCase() + id + "@test.com",
                "hash", "Test " + id, role);
        u.setId(id);
        return u;
    }

    static Project project(long id, User... members) {
        Project p = new Project("Proje " + id, "aciklama");
        p.setId(id);
        for (User m : members) {
            p.getMembers().add(m);
        }
        return p;
    }

    static Bug bug(long id, Project project, User reporter, BugStatus status) {
        Bug b = new Bug();
        b.setId(id);
        b.setTitle("Login hatasi " + id);
        b.setDescription("Yanlis sifrede uygulama cokuyor");
        b.setSeverity(Severity.HIGH);
        b.setStatus(status);
        b.setProject(project);
        b.setReporter(reporter);
        return b;
    }
}
