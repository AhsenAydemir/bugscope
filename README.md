# BugScope

Yazılım hatalarını takip etmek için geliştirilmiş bir web uygulaması. Yazılım Doğrulama ve Geçerleme dersi final projesidir.

Projenin ana konusu test otomasyonudur: her push'tan sonra testler Jenkins'te kendiliğinden çalışır, sorun yoksa uygulama yayına alınır.

## Uygulama ne yapar?

- **Tester** hata bildirir, çözülen hatayı doğrular.
- **Developer** kendisine atanan hatayı çözer.
- **Admin** kullanıcıları ve projeleri yönetir.
- Yeni hata yazılırken benzer kayıt varsa uyarı verir.

**Ana sayfa**

![Ana sayfa](resimler/genel-bakis.png)

**Hata listesi**

![Hata listesi](resimler/hata-listesi.png)

## Kullanılan teknolojiler

Java 21, Spring Boot, Maven, Thymeleaf, Bootstrap, H2, PostgreSQL, JUnit 5, Mockito, MockMvc, Selenium, JaCoCo, Jenkins, Gemini API (ücretsiz sürüm)

## Pipeline

Commit → Unit Test → Integration Test → E2E Test → AI Agent Test → Deploy

Bir test aşaması hata bulursa pipeline durur ve uygulama yayına alınmaz. Aşamalar `Jenkinsfile` içindedir.

**Jenkins'te başarıyla biten iki çalışma**

![Jenkins'te başarıyla biten iki çalışma](resimler/jenkins-asamalar.png)

## Testler

| Tür | Sayı | Komut |
|---|---|---|
| Unit | 66 | `.\mvnw test` |
| Integration | 21 | `.\mvnw verify` (unit testleri de çalıştırır) |
| E2E (Selenium) | 14 | `.\mvnw verify -Pe2e` |

JaCoCo ölçümüne göre testler kodun %90'ını çalıştırır. Test senaryoları `docs` klasöründedir.

## AI Agent

`ai-agent` klasöründeki ayrı bir Java programıdır. Uygulamanın sayfalarını gezer, kuralları ve mevcut testleri Gemini'ye gönderir. Gemini eksik testleri bulur ve en fazla 3 yeni senaryo yazar. Senaryolar Selenium ile uygulamada denenir ve sonuç HTML raporu olarak Jenkins'e eklenir.

Gemini cevap vermezse hazır 3 senaryo çalışır ve sonuç sarı olur.

**AI Agent raporu**

![AI Agent raporu](resimler/ai-agent-raporu.png)

## Çalıştırma

Java 21 gerekir. Proje klasöründe `.\mvnw spring-boot:run` yazıp tarayıcıda `http://localhost:8081` adresini açın. Varsayılan veritabanı H2'dir, ayrıca kurulum gerekmez.

| Rol | Kullanıcı adı | Şifre |
|---|---|---|
| Admin | admin | admin123 |
| Developer | developer | dev123 |
| Tester | tester | test123 |
