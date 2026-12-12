package com.bugscope.web.form;

import com.bugscope.model.Severity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Hata raporu formu. Eksik rapor kaydedilemez (dokuman 8. bolum). */
@Data
public class BugForm {

    @NotBlank(message = "Baslik zorunludur")
    @Size(min = 5, max = 200, message = "Baslik 5-200 karakter olmalidir")
    private String title;

    @NotBlank(message = "Aciklama zorunludur")
    @Size(min = 10, max = 4000, message = "Aciklama en az 10 karakter olmalidir")
    private String description;

    @NotBlank(message = "Hata adimlari zorunludur")
    @Size(max = 4000)
    private String stepsToReproduce;

    @NotBlank(message = "Beklenen sonuc zorunludur")
    @Size(max = 2000)
    private String expectedResult;

    @NotBlank(message = "Gerceklesen sonuc zorunludur")
    @Size(max = 2000)
    private String actualResult;

    @NotNull(message = "Onem derecesi secilmelidir")
    private Severity severity;

    /** Benzer hata uyarisi gosterildikten sonra kullanici "yine de kaydet" derse true olur. */
    private boolean confirmSimilar;
}
