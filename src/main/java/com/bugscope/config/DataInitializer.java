package com.bugscope.config;

import com.bugscope.model.*;
import com.bugscope.repository.BugRepository;
import com.bugscope.repository.BugStatusHistoryRepository;
import com.bugscope.repository.ProjectRepository;
import com.bugscope.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Veritabani bossa ornek kullanici, proje ve hata kayitlari ekler.
 * Demo, dashboard ve ileride Selenium testleri bu verilerle calisir.
 */
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final BugRepository bugRepository;
    private final BugStatusHistoryRepository historyRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        if (userRepository.count() > 0) {
            return;
        }
        userRepository.save(new User("admin", "admin@bugscope.com",
                passwordEncoder.encode("admin123"), "Sistem Yoneticisi", Role.ADMIN));
        User developer = userRepository.save(new User("developer", "developer@bugscope.com",
                passwordEncoder.encode("dev123"), "Ornek Gelistirici", Role.DEVELOPER));
        User tester = userRepository.save(new User("tester", "tester@bugscope.com",
                passwordEncoder.encode("test123"), "Ornek Tester", Role.TESTER));

        Project demo = new Project("Demo Web Uygulamasi", "BugScope ile test edilen ornek proje");
        demo.getMembers().add(developer);
        demo.getMembers().add(tester);
        projectRepository.save(demo);

        addBug(demo, tester, null, BugStatus.OPEN, Severity.HIGH,
                "Kullanici giris ekraninda yanlis sifre girildiginde hata olusuyor",
                "Giris ekraninda yanlis sifre girilince 500 hata sayfasi aciliyor.");
        addBug(demo, tester, null, BugStatus.OPEN, Severity.MEDIUM,
                "Sifre sifirlama e-postasi gelmiyor",
                "Sifremi unuttum formu gonderildiginde e-posta ulasmiyor.");
        addBug(demo, tester, developer, BugStatus.IN_PROGRESS, Severity.CRITICAL,
                "Yetkisiz kullanici yonetici sayfasina erisebiliyor",
                "Tester rolundeki kullanici /admin adresini acabiliyor.");
        addBug(demo, tester, developer, BugStatus.RESOLVED, Severity.LOW,
                "Bos form gonderilince bilgi mesaji gosterilmiyor",
                "Kayit formu bos gonderildiginde sayfa sadece yenileniyor.");
    }

    private void addBug(Project project, User reporter, User assignee, BugStatus status, Severity severity,
                        String title, String description) {
        Bug bug = new Bug();
        bug.setProject(project);
        bug.setReporter(reporter);
        bug.setAssignee(assignee);
        bug.setStatus(status);
        bug.setSeverity(severity);
        bug.setTitle(title);
        bug.setDescription(description);
        bug.setStepsToReproduce("1. Uygulamayi ac\n2. Ilgili ekrana git\n3. Islemi yap");
        bug.setExpectedResult("Islem hatasiz tamamlanmali");
        bug.setActualResult(description);
        if (status == BugStatus.RESOLVED) {
            bug.setResolutionNote("Ornek cozum aciklamasi");
        }
        bugRepository.save(bug);
        historyRepository.save(new BugStatusHistory(bug, null, BugStatus.OPEN, reporter, "Hata raporu olusturuldu"));
        if (status != BugStatus.OPEN) {
            historyRepository.save(new BugStatusHistory(bug, BugStatus.OPEN, status, assignee, "Ornek veri"));
        }
    }
}
