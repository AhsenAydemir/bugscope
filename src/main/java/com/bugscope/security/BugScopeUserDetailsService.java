package com.bugscope.security;

import com.bugscope.model.User;
import com.bugscope.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Spring Security giris sirasinda kullaniciyi veritabanindan buradan okur. */
@Service
@RequiredArgsConstructor
public class BugScopeUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Kullanici bulunamadi"));
        return org.springframework.security.core.userdetails.User
                .withUsername(user.getUsername())
                .password(user.getPassword())
                .roles(user.getRole().name())   // ROLE_ADMIN, ROLE_DEVELOPER, ROLE_TESTER
                .disabled(!user.isActive())     // pasif kullanici giris yapamaz
                .build();
    }
}
