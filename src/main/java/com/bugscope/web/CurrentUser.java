package com.bugscope.web;

import com.bugscope.model.User;
import com.bugscope.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.security.Principal;

/** Giris yapmis kullanicinin veritabanindaki User kaydini bulur. */
@Component
@RequiredArgsConstructor
public class CurrentUser {

    private final UserService userService;

    public User get(Principal principal) {
        return userService.getByUsername(principal.getName());
    }
}
