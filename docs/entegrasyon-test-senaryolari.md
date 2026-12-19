# BugScope – Entegrasyon (Integration) Test Senaryoları

Bu doküman, BugScope'un **katmanlarının birlikte doğru çalıştığını** kontrol eden entegrasyon testlerini listeler.
Unit testlerden farkı: burada **sahte (mock) nesne yoktur**. Uygulamanın tamamı (güvenlik, controller, service,
repository ve H2 veritabanı) gerçekten ayağa kalkar. Test bir HTTP isteği gönderir, sonra hem cevabı
(yönlendirme, sayfa adı, durum kodu) hem de **veritabanına gerçekten ne yazıldığını** kontrol eder.

E2E testlerinden farkı: tarayıcı yoktur. İstekler **MockMvc** ile doğrudan uygulamaya gönderilir, bu yüzden daha hızlıdır.

## Test ortamı

| Konu | Açıklama |
|---|---|
| Araç | JUnit 5 + Spring Boot Test + MockMvc + Spring Security Test |
| Uygulama | `@SpringBootTest`: uygulamanın tamamı açılır. `@AutoConfigureMockMvc`: gerçek port açmadan istek gönderilir |
| Veritabanı | H2 (hafızada) + demo veriler. PostgreSQL'e dokunulmaz |
| Testler arası temizlik | `@Transactional`: her test bitince veritabanı değişiklikleri geri alınır (rollback), testler birbirini etkilemez |
| Giriş yapmış kullanıcı | `@WithUserDetails("tester")`: kullanıcı veritabanından gerçek rolüyle yüklenir |
| CSRF | Form gönderen (POST) isteklere `.with(csrf())` eklenir, gerçek formdaki güvenlik anahtarı gibi |
| Ortak ayarlar | `IntegrationTestBase` sınıfı |
| Kod yeri | `src/test/java/com/bugscope/integration/` (sınıf adları `...IT` ile biter) |
| Çalıştırma | `mvnw verify` (unit testlerden sonra çalışır) |

Toplam: **21 test, 6 test sınıfı.**

HTTP durum kodları: **200** = sayfa açıldı, **3xx** = başka sayfaya yönlendirildi, **400** = iş kuralı ihlali, **403** = yetkisiz (erişim engellendi).

---

## 1. Uygulamanın açılması (`BugscopeApplicationIT`)

### Senaryo 1.1 – Uygulama ayağa kalkar ve demo veriler yüklenir
- **Test:** `uygulamaAyagaKalkarVeDemoVerilerYuklenir`
- **Adımlar:** Uygulama başlatılır, veritabanına bakılır.
- **Beklenen sonuç:** `admin`, `developer`, `tester` kullanıcıları vardır, en az 4 demo hata kaydı bulunur.

---

## 2. Giriş ve kayıt (`AuthControllerIT`)

### Senaryo 2.1 – Doğru şifreyle giriş
- **Test:** `dogruSifreyleGirisYapilirVeDashboardaYonlendirilir`
- **Adımlar:** `/login` formuna `tester / test123` gönderilir.
- **Beklenen sonuç:** Kullanıcı TESTER rolüyle giriş yapmış olur, ana sayfaya (`/`) yönlendirilir.

### Senaryo 2.2 – Yanlış şifre
- **Test:** `yanlisSifreReddedilir`
- **Adımlar:** `/login` formuna `tester / yanlis-sifre` gönderilir.
- **Beklenen sonuç:** Giriş yapılmaz, `/login?error` adresine yönlendirilir.

### Senaryo 2.3 – Kayıt olan kullanıcı TESTER olarak, şifresi şifrelenmiş kaydedilir
- **Test:** `kayitOlanKullaniciVeritabaninaTesterOlarakSifreliYazilir`
- **Adımlar:**
  1. `/register` formuna `yeniuye / gizli123` ve diğer bilgiler gönderilir.
  2. Veritabanındaki kayıt okunur.
  3. Yeni kullanıcıyla giriş yapılır.
- **Beklenen sonuç:** `/login?registered` adresine yönlendirilir. Rol TESTER'dır. Şifre düz metin olarak
  **saklanmaz**, BCrypt ile şifrelenmiştir. Yeni kullanıcı giriş yapabilir.

### Senaryo 2.4 – Giriş yapmadan korumalı sayfalara erişilemez
- **Test:** `girisYapmadanKorumaliSayfalaraErisilemez`
- **Adımlar:** Giriş yapmadan `/`, `/bugs`, `/projects`, `/admin/users` adresleri istenir.
- **Beklenen sonuç:** Hepsi `/login` sayfasına yönlendirilir.

---

## 3. Hata kayıtları (`BugControllerIT`)

### Senaryo 3.1 – Tester formdan hata açınca veritabanına OPEN olarak kaydedilir
- **Test:** `testerFormdanHataAcincaVeritabaninaOpenOlarakKaydedilir`
- **Kullanıcı:** tester
- **Adımlar:** Demo projeye dolu bir hata formu (önem: HIGH) gönderilir.
- **Beklenen sonuç:** Hata detay sayfasına yönlendirilir. Veritabanında 1 yeni hata vardır: durum OPEN,
  önem HIGH, raporlayan `tester`. Durum geçmişinde tek kayıt vardır (OPEN).

### Senaryo 3.2 – Eksik form kaydedilmez
- **Test:** `eksikFormKaydedilmezVeHataMesajiGosterilir`
- **Kullanıcı:** tester
- **Adımlar:** Başlığı boş, açıklaması çok kısa ("kisa") bir form gönderilir.
- **Beklenen sonuç:** Aynı form sayfası (`bugs/new`) alan hatalarıyla tekrar gösterilir. Veritabanındaki hata sayısı değişmez.

### Senaryo 3.3 – Developer hatayı üstüne alıp başlatınca durum ve geçmiş yazılır
- **Test:** `developerUzerineAlipBaslatincaDurumVeGecmisVeritabaninaYazilir`
- **Kullanıcı:** developer
- **Adımlar:**
  1. OPEN bir hata için "üzerime al" isteği gönderilir (`/bugs/{id}/assign`).
  2. Durum IN_PROGRESS yapılır (`/bugs/{id}/status`).
- **Beklenen sonuç:** Veritabanında durum IN_PROGRESS, atanan `developer`'dır. Durum geçmişinde ASSIGNED ve
  IN_PROGRESS kayıtları vardır ve ikisini de `developer` yapmıştır.

### Senaryo 3.4 – Kural dışı durum geçişi reddedilir, veritabanı değişmez
- **Test:** `kuralDisiDurumGecisiReddedilirVeVeritabaniDegismez`
- **Kullanıcı:** developer
- **Adımlar:** OPEN bir hata doğrudan RESOLVED yapılmaya çalışılır.
- **Beklenen sonuç:** 400 cevabı ve iş kuralı hata sayfası (`error/business`) gelir. Durum OPEN kalır, geçmişe kayıt yazılmaz.

### Senaryo 3.5 – Tester hatayı reddedemez
- **Test:** `testerHatayiReddedemez`
- **Kullanıcı:** tester
- **Adımlar:** Tester kendi OPEN hatasını REJECTED yapmaya çalışır.
- **Beklenen sonuç:** 403 cevabı ve "erişim engellendi" sayfası gelir. Durum OPEN kalır.

### Senaryo 3.6 – Tester başka tester'ın raporunu açamaz
- **Test:** `testerBaskaTesterinRaporunuAcamaz`
- **Kullanıcı:** tester
- **Adımlar:**
  1. Aynı projeye ikinci bir tester (`tester2`) eklenir ve o bir hata açar.
  2. `tester`, bu hatanın detay sayfasını açmaya çalışır.
  3. `tester`, kendi açtığı hatanın detay sayfasını açar.
- **Beklenen sonuç:** Başkasının raporu için 403 ve "erişim engellendi" sayfası gelir. Kendi raporu normal açılır.

---

## 4. Projeler (`ProjectControllerIT`)

**Ön koşul:** Her testten önce hiç üyesi olmayan "Gizli Proje" eklenir.

### Senaryo 4.1 – Tester sadece üye olduğu projeleri görür
- **Test:** `testerSadeceUyeOlduguProjeleriGorur`
- **Beklenen sonuç:** Proje listesinde "Demo Web Uygulamasi" vardır, "Gizli Proje" yoktur.

### Senaryo 4.2 – Admin tüm projeleri görür
- **Test:** `adminTumProjeleriGorur`
- **Beklenen sonuç:** Listede iki proje de vardır ve listedeki proje sayısı veritabanındaki proje sayısına eşittir.

### Senaryo 4.3 – Üye olunmayan projeye erişilemez
- **Test:** `uyeOlunmayanProjeyeErisilemez`
- **Kullanıcı:** developer
- **Adımlar:** "Gizli Proje"nin detay sayfası ve bu projeye göre filtrelenmiş hata listesi istenir; sonra demo proje açılır.
- **Beklenen sonuç:** Gizli proje için iki istek de 403 alır. Demo proje normal açılır.

---

## 5. Dashboard (`DashboardControllerIT`)

**Ön koşul:** Her testten önce `tester` ve `developer`'ın üye olmadığı "Diger Proje" ve içinde
başka bir tester'ın açtığı bir CRITICAL hata eklenir.

### Senaryo 5.1 – Admin tüm sistemi görür
- **Test:** `adminTumSistemiGorur`
- **Beklenen sonuç:** Dashboard'daki toplam, veritabanındaki tüm hata sayısına eşittir. Proje dağılımında iki proje de vardır.
  Kritik sayısı, veritabanındaki aktif (OPEN, ASSIGNED, IN_PROGRESS, REOPENED) kritik hata sayısına eşittir.

### Senaryo 5.2 – Tester sadece kendi raporlarını görür
- **Test:** `testerSadeceKendiRaporlariniGorur`
- **Beklenen sonuç:** Toplam, tester'ın kendi raporlarının sayısına eşittir. "Diger Proje" görünmez.
  Sayfada toplam sayısı doğru yazılır ve "Geliştirici Performansı" bölümü tester'a gösterilmez.

### Senaryo 5.3 – Developer sadece üye olduğu projelerin hatalarını görür
- **Test:** `developerSadeceUyeOlduguProjelerinHatalariniGorur`
- **Beklenen sonuç:** Toplam, demo projedeki hata sayısına eşittir. Proje dağılımında sadece "Demo Web Uygulamasi" vardır.
  Developer performans listesinde `developer` yer alır.

---

## 6. Yönetici işlemleri (`AdminControllerIT`)

### Senaryo 6.1 – Tester ve developer admin sayfalarına giremez
- **Test:** `testerVeDeveloperAdminSayfalarinaGiremez`
- **Adımlar:** Tester ve developer olarak `/admin/users` ve `/admin/projects` açılmaya çalışılır, ayrıca POST ile
  "Yetkisiz Proje" oluşturulmaya çalışılır.
- **Beklenen sonuç:** Hepsi 403 alır. "Yetkisiz Proje" veritabanına yazılmaz.

### Senaryo 6.2 – Admin kullanıcı listesini görür
- **Test:** `adminKullaniciListesiniGorur`
- **Beklenen sonuç:** `admin/users` sayfası açılır, listedeki kullanıcı sayısı veritabanındaki kullanıcı sayısına eşittir.

### Senaryo 6.3 – Admin proje açınca veritabanına kaydedilir
- **Test:** `adminProjeAcincaVeritabaninaKaydedilir`
- **Adımlar:**
  1. "Mobil Uygulama" adlı proje oluşturulur.
  2. Aynı isim küçük harfle ("mobil uygulama") tekrar gönderilir.
- **Beklenen sonuç:** İlk istekte proje veritabanına yazılır. İkincisinde hata mesajı gösterilir ve proje sayısı artmaz.

### Senaryo 6.4 – Admin kullanıcının rolünü değiştirir
- **Test:** `adminKullanicininRolunuDegistirir`
- **Adımlar:** TESTER rolünde yeni bir kullanıcı oluşturulur, admin onun rolünü DEVELOPER yapar.
- **Beklenen sonuç:** Kullanıcılar sayfasına yönlendirilir, veritabanında rol DEVELOPER olur.

---

## Senaryo – test eşleşme özeti

| No | Senaryo | Test sınıfı | Test metodu |
|---|---|---|---|
| 1.1 | Uygulama açılır, demo veriler yüklenir | BugscopeApplicationIT | uygulamaAyagaKalkarVeDemoVerilerYuklenir |
| 2.1 | Doğru şifreyle giriş | AuthControllerIT | dogruSifreyleGirisYapilirVeDashboardaYonlendirilir |
| 2.2 | Yanlış şifre | AuthControllerIT | yanlisSifreReddedilir |
| 2.3 | Kayıt: TESTER + şifreli | AuthControllerIT | kayitOlanKullaniciVeritabaninaTesterOlarakSifreliYazilir |
| 2.4 | Girişsiz erişim engeli | AuthControllerIT | girisYapmadanKorumaliSayfalaraErisilemez |
| 3.1 | Hata açılır, OPEN kaydedilir | BugControllerIT | testerFormdanHataAcincaVeritabaninaOpenOlarakKaydedilir |
| 3.2 | Eksik form kaydedilmez | BugControllerIT | eksikFormKaydedilmezVeHataMesajiGosterilir |
| 3.3 | Üstüne alma + başlatma | BugControllerIT | developerUzerineAlipBaslatincaDurumVeGecmisVeritabaninaYazilir |
| 3.4 | Kural dışı geçiş reddi | BugControllerIT | kuralDisiDurumGecisiReddedilirVeVeritabaniDegismez |
| 3.5 | Tester reddedemez | BugControllerIT | testerHatayiReddedemez |
| 3.6 | Başkasının raporu görülemez | BugControllerIT | testerBaskaTesterinRaporunuAcamaz |
| 4.1 | Tester sadece üye projeleri görür | ProjectControllerIT | testerSadeceUyeOlduguProjeleriGorur |
| 4.2 | Admin tüm projeleri görür | ProjectControllerIT | adminTumProjeleriGorur |
| 4.3 | Üye olunmayan projeye erişim engeli | ProjectControllerIT | uyeOlunmayanProjeyeErisilemez |
| 5.1 | Admin dashboard | DashboardControllerIT | adminTumSistemiGorur |
| 5.2 | Tester dashboard | DashboardControllerIT | testerSadeceKendiRaporlariniGorur |
| 5.3 | Developer dashboard | DashboardControllerIT | developerSadeceUyeOlduguProjelerinHatalariniGorur |
| 6.1 | Admin sayfaları yetki engeli | AdminControllerIT | testerVeDeveloperAdminSayfalarinaGiremez |
| 6.2 | Admin kullanıcı listesi | AdminControllerIT | adminKullaniciListesiniGorur |
| 6.3 | Admin proje oluşturma | AdminControllerIT | adminProjeAcincaVeritabaninaKaydedilir |
| 6.4 | Admin rol değiştirme | AdminControllerIT | adminKullanicininRolunuDegistirir |

Sonuçlar `mvnw verify` çıktısında, Jenkins'teki "Integration Test" aşamasında ve `target/failsafe-reports/` klasöründe görülür.
