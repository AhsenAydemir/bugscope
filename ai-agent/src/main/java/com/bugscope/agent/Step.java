package com.bugscope.agent;

/**
 * Senaryonun tek bir adimi.
 *
 * @param action ne yapilacak
 * @param target sayfadaki elemanin id'si (gerekmiyorsa bos)
 * @param value  yazilacak / secilecek / aranacak metin (gerekmiyorsa bos)
 */
public record Step(Action action, String target, String value) {

    /** Agent'in yapabilecegi TUM isler. Yapay zeka bu listenin disina cikamaz. */
    public enum Action {
        GIRIS("\"%2$s\" kullanıcısıyla giriş yap", false),
        CIKIS("Çıkış yap", false),
        SAYFA_AC("%2$s sayfasını aç", false),
        YAZ("%1$s alanına \"%2$s\" yaz", false),
        SEC("%1$s listesinden \"%2$s\" seç", false),
        TIKLA("%1$s öğesine tıkla", false),
        GORUNUR("Kontrol: %1$s görünüyor", true),
        GORUNMEZ("Kontrol: %1$s görünmüyor", true),
        METIN_ICERIR("Kontrol: %1$s içinde \"%2$s\" yazıyor", true),
        SAYFADA_YAZAR("Kontrol: sayfada \"%2$s\" yazıyor", true),
        SAYFADA_YAZMAZ("Kontrol: sayfada \"%2$s\" yazmıyor", true),
        SECENEK_VAR("Kontrol: %1$s listesinde \"%2$s\" seçeneği var", true),
        SECENEK_YOK("Kontrol: %1$s listesinde \"%2$s\" seçeneği yok", true);

        private final String text;
        private final boolean check;

        Action(String text, boolean check) {
            this.text = text;
            this.check = check;
        }

        /** Kontrol adimi mi (sonuca bakar), yoksa islem adimi mi (bir sey yapar)? */
        public boolean isCheck() {
            return check;
        }
    }

    public Step {
        target = target == null ? "" : target.trim();
        value = value == null ? "" : value;
    }

    /** Raporda gorunen okunur hali. */
    public String describe() {
        return action.text.formatted(target, value);
    }
}
