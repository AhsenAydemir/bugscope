package com.bugscope.service;

import com.bugscope.exception.BusinessException;
import com.bugscope.exception.NotFoundException;
import com.bugscope.model.Role;
import com.bugscope.model.User;
import com.bugscope.repository.UserRepository;
import com.bugscope.web.form.RegisterForm;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    /** Disaridan kayit olan herkes TESTER olur; rolunu sonra ADMIN degistirir. */
    @Transactional
    public User register(RegisterForm form) {
        String username = form.getUsername().trim();
        String email = form.getEmail().trim().toLowerCase();

        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new BusinessException("Bu kullanici adi zaten kullaniliyor.");
        }
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessException("Bu e-posta adresi zaten kullaniliyor.");
        }
        User user = new User(username, email, passwordEncoder.encode(form.getPassword()),
                form.getFullName().trim(), Role.TESTER);
        return userRepository.save(user);
    }

    public User getByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new NotFoundException("Kullanici bulunamadi: " + username));
    }

    public User getById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Kullanici bulunamadi: " + id));
    }

    public List<User> findAll(User actor) {
        requireAdmin(actor);
        return userRepository.findAll();
    }

    @Transactional
    public User changeRole(Long userId, Role newRole, User actor) {
        requireAdmin(actor);
        User user = getById(userId);
        if (user.getId().equals(actor.getId())) {
            throw new BusinessException("Admin kendi rolunu degistiremez.");
        }
        user.setRole(newRole);
        return userRepository.save(user);
    }

    @Transactional
    public User setActive(Long userId, boolean active, User actor) {
        requireAdmin(actor);
        User user = getById(userId);
        if (user.getId().equals(actor.getId())) {
            throw new BusinessException("Admin kendini pasif yapamaz.");
        }
        user.setActive(active);
        return userRepository.save(user);
    }

    /** Arayuzden bagimsiz, backend tarafinda yetki kontrolu. */
    static void requireAdmin(User actor) {
        if (actor == null || actor.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Bu islem icin ADMIN yetkisi gerekir.");
        }
    }
}
