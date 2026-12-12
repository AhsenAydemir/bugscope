package com.bugscope.config;

import com.bugscope.model.Project;
import com.bugscope.model.Role;
import com.bugscope.model.User;
import com.bugscope.repository.ProjectRepository;
import com.bugscope.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Veritabani bossa ornek kullanici ve proje ekler.
 * Demo ve Selenium testleri bu hesaplarla giris yapar.
 */
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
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
    }
}
