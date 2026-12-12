package com.bugscope.service;

import com.bugscope.exception.BusinessException;
import com.bugscope.model.Role;
import com.bugscope.model.User;
import com.bugscope.repository.UserRepository;
import com.bugscope.web.form.RegisterForm;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository, passwordEncoder);
    }

    private RegisterForm form() {
        RegisterForm f = new RegisterForm();
        f.setUsername("ayse");
        f.setEmail("Ayse@Test.com");
        f.setFullName("Ayse Yilmaz");
        f.setPassword("gizli123");
        return f;
    }

    @Test
    @DisplayName("Kayit olan kullanici TESTER olur ve sifresi sifrelenir")
    void registerCreatesTesterWithEncodedPassword() {
        when(passwordEncoder.encode("gizli123")).thenReturn("$2a$hash");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User user = userService.register(form());

        assertThat(user.getRole()).isEqualTo(Role.TESTER);
        assertThat(user.getPassword()).isEqualTo("$2a$hash");
        assertThat(user.getEmail()).isEqualTo("ayse@test.com");
    }

    @Test
    @DisplayName("Ayni kullanici adiyla ikinci hesap acilamaz")
    void duplicateUsernameIsRejected() {
        when(userRepository.existsByUsernameIgnoreCase("ayse")).thenReturn(true);

        assertThatThrownBy(() -> userService.register(form()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("kullanici adi");
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Ayni e-posta ile ikinci hesap acilamaz")
    void duplicateEmailIsRejected() {
        when(userRepository.existsByUsernameIgnoreCase("ayse")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("ayse@test.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.register(form()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("e-posta");
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("ADMIN olmayan kullanici rol degistiremez")
    void nonAdminCannotChangeRole() {
        User tester = TestData.user(4, Role.TESTER);
        assertThatThrownBy(() -> userService.changeRole(5L, Role.ADMIN, tester))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("ADMIN olmayan kullanici baska kullaniciyi pasif yapamaz")
    void nonAdminCannotDeactivate() {
        User developer = TestData.user(2, Role.DEVELOPER);
        assertThatThrownBy(() -> userService.setActive(5L, false, developer))
                .isInstanceOf(AccessDeniedException.class);
    }
}
