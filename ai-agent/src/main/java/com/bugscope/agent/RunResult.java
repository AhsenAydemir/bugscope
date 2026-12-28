package com.bugscope.agent;

/**
 * Bir senaryonun tek calistirilmasinin sonucu.
 *
 * @param failedStep kalan adimin sirasi (1'den baslar), gectiyse 0
 * @param message    ne oldu
 * @param pageState  hata anindaki sayfa (adres, elemanlar, metin)
 * @param screenshot son sayfanin resmi (PNG), cekilemediyse bos
 */
public record RunResult(Status status, int failedStep, String message, String pageState, byte[] screenshot) {

    public enum Status {
        /** Butun adimlar ve kontroller basarili. */
        PASSED,
        /** Bir KONTROL adimi tutmadi: uygulama beklenenden farkli davrandi. */
        CHECK_FAILED,
        /** Bir ISLEM adimi yapilamadi (ornegin buton bulunamadi): kural hakkinda bir sey soylemez. */
        STEP_ERROR
    }

    public RunResult(Status status, int failedStep, String message, String pageState) {
        this(status, failedStep, message, pageState, new byte[0]);
    }

    public static RunResult passed() {
        return new RunResult(Status.PASSED, 0, "", "");
    }

    public RunResult withScreenshot(byte[] png) {
        return new RunResult(status, failedStep, message, pageState, png);
    }

    /** Senaryonun kendisi yanlissa kalan kontrol, kural hakkinda bir sey soylemez. */
    public RunResult asStepError() {
        return new RunResult(Status.STEP_ERROR, failedStep, message, pageState, screenshot);
    }

    public boolean isPassed() {
        return status == Status.PASSED;
    }
}
