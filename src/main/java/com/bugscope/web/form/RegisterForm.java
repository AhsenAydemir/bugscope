package com.bugscope.web.form;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Kayit formu. Bos veya gecersiz alanlar @Valid ile backend'de reddedilir. */
@Data
public class RegisterForm {

    @NotBlank(message = "Kullanici adi zorunludur")
    @Size(min = 3, max = 50, message = "Kullanici adi 3-50 karakter olmalidir")
    private String username;

    @NotBlank(message = "E-posta zorunludur")
    @Email(message = "Gecerli bir e-posta girin")
    private String email;

    @NotBlank(message = "Ad soyad zorunludur")
    @Size(max = 100)
    private String fullName;

    @NotBlank(message = "Sifre zorunludur")
    @Size(min = 6, max = 100, message = "Sifre en az 6 karakter olmalidir")
    private String password;
}
