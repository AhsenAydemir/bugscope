package com.bugscope.agent;

import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.NoAlertPresentException;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Headless Chrome. Senaryolar ve kesif ayni tarayici islemlerini kullanir. */
class Browser implements AutoCloseable {

    /** Sayfadaki id'li ve gorunur elemanlari, yapay zekanin okuyabilecegi kisa satirlara cevirir. */
    private static final String DESCRIBE_ELEMENTS = """
            const lines = [];
            for (const e of document.querySelectorAll('[id]')) {
              const tag = e.tagName.toLowerCase();
              const visible = e.getClientRects().length > 0;
              if (!visible && e.id !== 'bug-status-text') continue;
              let line = '#' + e.id + ' <' + tag + (e.type && tag !== 'button' ? ' ' + e.type : '') + '>';
              if (tag === 'select') line += ' secenekler=' + [...e.options].map(o => o.value).join('|');
              else if (tag !== 'form' && tag !== 'table' && tag !== 'input' && tag !== 'textarea') {
                const text = e.textContent.trim().replace(/\\s+/g, ' ');
                if (text) line += ' "' + text.slice(0, 80) + '"';
              }
              if (e.required) line += ' (zorunlu)';
              lines.push(line);
            }
            return lines;
            """;

    /** Tiklaninca yeni sayfa acilir mi? Link veya eksiksiz doldurulmus formun gonder butonu ise evet. */
    private static final String OPENS_PAGE = """
            const e = arguments[0];
            return e.matches('a[href]') || (e.type === 'submit' && !!e.form && e.form.checkValidity());
            """;

    private static final int MAX_TEXT = 2500;
    private static final Duration PAGE_WAIT = Duration.ofSeconds(20);

    /** Selenium'un "CDP version" uyarilari Jenkins konsolunu doldurmasin. */
    private static final Logger SELENIUM_LOG = Logger.getLogger("org.openqa.selenium");

    static {
        SELENIUM_LOG.setLevel(Level.SEVERE);
    }

    private final ChromeDriver driver;
    private final String baseUrl;

    Browser(String baseUrl) {
        this.baseUrl = baseUrl;
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--headless=new", "--window-size=1400,1000", "--no-sandbox", "--disable-dev-shm-usage");
        // E2ETestBase'deki gibi: Chrome'un sifre pencereleri tiklamalari engellemesin
        options.setExperimentalOption("prefs", Map.of(
                "credentials_enable_service", false,
                "profile.password_manager_enabled", false,
                "profile.password_manager_leak_detection", false));
        options.addArguments("--disable-features=PasswordLeakDetection");
        driver = new ChromeDriver(options);
        driver.manage().timeouts().pageLoadTimeout(Duration.ofSeconds(30));
    }

    /** Sadece test uygulamasinin icindeki sayfalar acilabilir. */
    void open(String path) {
        URI target = URI.create(baseUrl).resolve(path);
        if (!target.toString().startsWith(baseUrl + "/")) {
            throw new IllegalArgumentException("Uygulama dışında bir adres açılamaz: " + path);
        }
        driver.get(target.toString());
    }

    void login(String username, String password) {
        open("/login");
        type("username", username);
        type("password", password);
        click("login-button");
    }

    WebElement find(String id) {
        return driver.findElement(By.id(id));
    }

    boolean isVisible(String id) {
        return driver.findElements(By.id(id)).stream().anyMatch(WebElement::isDisplayed);
    }

    void type(String id, String text) {
        WebElement element = find(id);
        element.clear();
        element.sendKeys(text);
    }

    void click(String id) {
        WebElement element = find(id);
        driver.executeScript("arguments[0].scrollIntoView({block: 'center'});", element);
        boolean opensPage = (Boolean) driver.executeScript(OPENS_PAGE, element);
        WebElement oldPage = driver.findElement(By.tagName("html"));
        element.click();
        try {
            driver.switchTo().alert().accept(); // "Silinsin mi?" gibi onay penceresi
        } catch (NoAlertPresentException e) {
            // pencere yok, devam
        }
        if (opensPage) {
            // Yeni sayfa gelmeden sonraki adima gecilirse form yarida kalir
            new WebDriverWait(driver, PAGE_WAIT).until(ExpectedConditions.stalenessOf(oldPage));
            new WebDriverWait(driver, PAGE_WAIT).until(d ->
                    "complete".equals(driver.executeScript("return document.readyState")));
        }
    }

    String pageText() {
        return driver.findElement(By.tagName("body")).getText();
    }

    @SuppressWarnings("unchecked")
    List<String> elements() {
        return (List<String>) ((JavascriptExecutor) driver).executeScript(DESCRIBE_ELEMENTS);
    }

    /** Sayfadaki, uygulamaya ait linklerin adresleri (ornegin /bugs/1). */
    @SuppressWarnings("unchecked")
    List<String> links() {
        return (List<String>) ((JavascriptExecutor) driver).executeScript("""
                return [...document.querySelectorAll('a[href]')]
                  .map(a => new URL(a.href))
                  .filter(u => u.origin === location.origin)
                  .map(u => u.pathname);
                """);
    }

    String path() {
        URI uri = URI.create(driver.getCurrentUrl());
        return uri.getPath() + (uri.getQuery() == null ? "" : "?" + uri.getQuery());
    }

    /** Hata anindaki sayfanin ozeti: adres, elemanlar, gorunen metin. */
    String describePage() {
        String text = pageText();
        return "Adres: " + path() + "\nElemanlar:\n" + String.join("\n", elements())
                + "\nGörünen metin:\n" + text.substring(0, Math.min(text.length(), MAX_TEXT));
    }

    /** Rapor icin sayfanin resmi (sol menu haric). Cekilemezse bos doner, testin sonucunu etkilemez. */
    byte[] screenshot() {
        try {
            driver.executeScript("window.scrollTo(0, 0);");
            List<WebElement> content = driver.findElements(By.cssSelector("main.content"));
            return content.isEmpty() ? driver.getScreenshotAs(OutputType.BYTES)
                    : content.getFirst().getScreenshotAs(OutputType.BYTES);
        } catch (WebDriverException e) {
            return new byte[0];
        }
    }

    @Override
    public void close() {
        driver.quit();
    }
}
