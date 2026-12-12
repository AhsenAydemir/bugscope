package com.bugscope.web.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ProjectForm {

    @NotBlank(message = "Proje adi zorunludur")
    @Size(min = 3, max = 100, message = "Proje adi 3-100 karakter olmalidir")
    private String name;

    @Size(max = 1000)
    private String description;
}
