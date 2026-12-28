package com.bugscope.e2e;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.time.Duration;
import java.util.Map;

/**
 * Tum Selenium (E2E) testlerinin ortak ayarlari.
 *
 * - @SpringBootTest(RANDOM_PORT): uygulama GERCEK bir web sunucusu olarak bos bir portta acilir.
 *   (Integration testlerdeki MockMvc'den farki: burada istekleri gercek tarayici gonderir.)
 * - Veritabani: varsayilan profildeki H2 + DataInitializer demo verileri. PostgreSQL'e dokunulmaz.
 * - Tarayici ayri bir is parcaciginda calistigi icin @Transactional (rollback) kullanilamaz.
 *   Bu yuzden her test kendine ozgu veri (benzersiz baslik / kullanici adi) kullanir.
 * - Her test icin yeni bir Chrome acilir, test bitince kapatilir: testler birbirinin oturumunu etkilemez.
 * - Varsayilan: headless (pencere acilmaz, Jenkins icin). Tarayiciyi gormek icin:
 *   mvn verify -Pe2e -De2e.headless=false
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class E2ETestBase {

    /** DataInitializer'in ekledigi ornek proje. */
    protected static final String DEMO_PROJECT = "Demo Web Uygulamasi";

    @LocalServerPort
    private int port;

    protected WebDriver driver;
    protected WebDriverWait wait;

    @BeforeEach
    void openBrowser() {
        driver = newBrowser();
        wait = new WebDriverWait(driver, Duration.ofSeconds(10));
        // Buton tiklaninca sayfa yeniden yuklenir. Bekleme sirasinda eski sayfadaki bir eleman okunursa
        // StaleElementReferenceException firlar; bu durumda hata verme, yeni sayfayla tekrar dene.
        wait.ignoring(StaleElementReferenceException.class);
    }

    private WebDriver newBrowser() {
        ChromeOptions options = new ChromeOptions();
        if (Boolean.parseBoolean(System.getProperty("e2e.headless", "true"))) {
            options.addArguments("--headless=new");
        }
        options.addArguments("--window-size=1400,1000", "--no-sandbox", "--disable-dev-shm-usage");
        // Chrome'un sifre kaydetme / "sifreniz sizdirilmis" pencereleri testteki tiklamalari engelleyebilir: kapatilir.
        options.setExperimentalOption("prefs", Map.of(
                "credentials_enable_service", false,
                "profile.password_manager_enabled", false,
                "profile.password_manager_leak_detection", false));
        options.addArguments("--disable-features=PasswordLeakDetection");
        // ChromeDriver'i Selenium Manager otomatik bulur/indirir, elle kurulum gerekmez.
        return new ChromeDriver(options);
    }

    @AfterEach
    void closeBrowser() {
        if (driver != null) {
            driver.quit();
        }
    }

    // ---- Yardimci metotlar: testleri kisa ve okunur tutar ----

    protected String url(String path) {
        return "http://localhost:" + port + path;
    }

    protected void open(String path) {
        driver.get(url(path));
    }

    /** id'si verilen eleman gorunene kadar bekler (en fazla 10 sn) ve onu dondurur. */
    protected WebElement byId(String id) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(By.id(id)));
    }

    protected boolean exists(String id) {
        return !driver.findElements(By.id(id)).isEmpty();
    }

    protected void type(String id, String text) {
        WebElement el = byId(id);
        el.clear();
        el.sendKeys(text);
    }

    /**
     * Butonu ekranin ortasina kaydirip tiklar. Sayfanin altinda kalan butonlarda
     * (ornegin hata detayindaki "Durumu Guncelle") headless Chrome'da tiklamanin kaybolmasini onler.
     */
    protected void click(String id) {
        WebElement el = wait.until(ExpectedConditions.elementToBeClickable(By.id(id)));
        ((JavascriptExecutor) driver).executeScript("arguments[0].scrollIntoView({block: 'center'});", el);
        el.click();
    }

    protected void selectValue(String id, String value) {
        new Select(byId(id)).selectByValue(value);
    }

    /** Giris sayfasindan kullanici adi + sifre ile giris yapar. */
    protected void login(String username, String password) {
        open("/login");
        type("username", username);
        type("password", password);
        click("login-button");
    }

    /** Giris yapar ve panelin (dashboard) acildigini bekler. */
    protected void loginSuccessfully(String username, String password) {
        login(username, password);
        wait.until(ExpectedConditions.textToBe(By.id("nav-username"), username));
    }

    protected void logout() {
        click("logout-button");
        byId("logout-message");
    }

    /**
     * Verilen projede yeni hata raporu acar, detay sayfasinin yolunu (/bugs/{id}) dondurur.
     * Baslik benzersiz olmali; yoksa benzer hata uyarisi cikar ve detay sayfasi acilmaz.
     */
    protected String createBug(String projectName, String title, String description, String severity) {
        open("/projects");
        driver.findElement(By.linkText(projectName)).click();
        click("new-bug-button");

        type("bug-title", title);
        type("bug-description", description);
        type("bug-steps", "1. Uygulamaya gir\n2. Aciklamadaki adimlari uygula");
        type("bug-expected", "Beklenen davranis gorulur");
        type("bug-actual", "Aciklamadaki sorun olusur");
        selectValue("bug-severity", severity);
        click("bug-submit");

        wait.until(ExpectedConditions.urlMatches(".*/bugs/\\d+$"));
        return driver.getCurrentUrl().substring(url("").length());
    }

    /** Hata detay sayfasindaki durum (OPEN, ASSIGNED ...). Gizli span'dan okunur. */
    protected String bugStatus() {
        return driver.findElement(By.id("bug-status-text")).getAttribute("textContent").trim();
    }
}
