# BugScope – E2E (Uçtan Uca) Test Senaryoları

Bu doküman, BugScope uygulamasının kullanıcı gözünden test edilen temel iş akışlarını listeler.
Her senaryo Selenium WebDriver ile **gerçek bir Chrome tarayıcısında** otomatik olarak çalıştırılır:
test, kullanıcı gibi sayfayı açar, alanlara yazar, butonlara basar ve ekranda görünen sonucu kontrol eder.

## Test ortamı

| Konu | Açıklama |
|---|---|
| Araç | Selenium WebDriver 4 + Chrome (varsayılan: headless, yani pencere açılmadan) |
| Uygulama | Test başlarken `@SpringBootTest(RANDOM_PORT)` ile boş bir portta gerçek sunucu olarak açılır |
| Veritabanı | H2 (hafızada) + demo veriler. PostgreSQL'e dokunulmaz |
| Demo kullanıcılar | `admin/admin123`, `developer/dev123`, `tester/test123` |
| Kod yeri | `src/test/java/com/bugscope/e2e/` (sınıf adları `...E2E` ile biter) |
| Çalıştırma | `mvnw verify -Pe2e` (sadece E2E testleri) |
| Tarayıcıyı görerek çalıştırma | `mvnw verify -Pe2e -De2e.headless=false` |

Toplam: **14 senaryo, 6 test sınıfı, 14 test metodu** (her senaryo bir teste karşılık gelir).

---

## 1. Giriş, çıkış ve kayıt (`LoginE2E`)

### Senaryo 1.1 – Doğru bilgilerle giriş
- **Test:** `LoginE2E.dogruSifreyleGirisYapilincaDashboardAcilir`
- **Adımlar:**
  1. Giriş sayfasını aç (`/login`).
  2. Kullanıcı adı `tester`, şifre `test123` yaz.
  3. "Giriş Yap" butonuna bas.
- **Beklenen sonuç:** Ana sayfa (dashboard) açılır, menüde kullanıcı adı `tester` görünür, istatistik kartları dolu gelir.

### Senaryo 1.2 – Yanlış şifreyle giriş
- **Test:** `LoginE2E.yanlisSifredeHataMesajiGosterilirVeGirisYapilmaz`
- **Adımlar:**
  1. Giriş sayfasını aç.
  2. Kullanıcı adı `tester`, şifre `yanlis-sifre` yaz ve "Giriş Yap"a bas.
- **Beklenen sonuç:** "Kullanıcı adı veya şifre hatalı" mesajı çıkar, kullanıcı giriş sayfasında kalır, sisteme girilmez.

### Senaryo 1.3 – Çıkış yapma
- **Test:** `LoginE2E.cikisYapinceGirisSayfasinaDonulurVeKorumaliSayfaAcilmaz`
- **Adımlar:**
  1. `developer / dev123` ile giriş yap.
  2. Menüdeki "Çıkış" butonuna bas.
  3. Adres çubuğuna `/bugs` yazarak korumalı bir sayfaya gitmeyi dene.
- **Beklenen sonuç:** "Çıkış yapıldı" mesajı görünür. Korumalı sayfa açılmaz, kullanıcı giriş sayfasına yönlendirilir.

### Senaryo 1.4 – Yeni kullanıcı kaydı
- **Test:** `LoginE2E.yeniKullaniciKayitOlupGirisYapabilir`
- **Adımlar:**
  1. Kayıt sayfasını aç (`/register`).
  2. Kullanıcı adı, e-posta, ad soyad ve şifre (`sifre123`) gir, "Kayıt Ol"a bas.
  3. Açılan giriş sayfasında yeni kullanıcı adı ve şifreyle giriş yap.
- **Beklenen sonuç:** "Kayıt başarılı" mesajı çıkar. Yeni kullanıcı giriş yapabilir ve menüde kendi adını görür.

---

## 2. Hata yaşam döngüsü – ana iş akışı (`BugLifecycleE2E`)

### Senaryo 2.1 – Hatanın açılıştan kapanışa kadar tüm yolculuğu
- **Test:** `BugLifecycleE2E.hataAcilistanKapanisaKadarTumYasamDongusu`
- **Adımlar:**
  1. **Tester** giriş yapar, "Demo Web Uygulamasi" projesine girer, "+ Yeni Hata Raporu"na basar.
  2. Başlık, açıklama, adımlar, beklenen/gerçekleşen sonuç ve önem derecesini (HIGH) doldurup kaydeder. Çıkış yapar.
  3. **Developer** giriş yapar, hatayı açar, "Üzerime al" butonuna basar.
  4. Durumu "IN_PROGRESS" yapar.
  5. Çözüm açıklaması yazarak durumu "RESOLVED" yapar. Çıkış yapar.
  6. **Hatayı raporlayan tester** giriş yapar, hatayı "VERIFIED" yapar, ardından "CLOSED" yapar.
- **Beklenen sonuç:**
  - Kayıttan sonra hata detay sayfası açılır, durum `OPEN`, raporlayan `tester` görünür.
  - Her adımdan sonra ekrandaki durum sırasıyla `ASSIGNED → IN_PROGRESS → RESOLVED → VERIFIED → CLOSED` olur.
  - Atanan kişi `developer` görünür, çözüm açıklaması detay sayfasında gösterilir.
  - Kapalı hatada tester'ın yapabileceği durum değişikliği kalmaz.
  - "Durum geçmişi" listesinde 6 kayıt bulunur (oluşturma + 5 değişiklik).

### Senaryo 2.2 – Çözüm açıklaması olmadan RESOLVED yapılamaz
- **Test:** `BugLifecycleE2E.developerCozumAciklamasiYazmadanResolvedYapamaz`
- **Adımlar:**
  1. Tester yeni bir hata açar.
  2. Developer hatayı üzerine alır ve "IN_PROGRESS" yapar.
  3. Developer not alanını **boş bırakarak** "RESOLVED" seçer ve "Durumu Güncelle"ye basar.
- **Beklenen sonuç:** "RESOLVED için çözüm açıklaması zorunludur" uyarısı çıkar. Hatanın durumu `IN_PROGRESS` olarak kalır.

### Senaryo 2.3 – Reddedilen hatanın durumu kilitlenir (kural K24 ve K29)
- **Test:** `BugLifecycleE2E.developerHatayiReddederVeReddedilenHataninDurumuArtikDegistirilemez`
- **Adımlar:**
  1. Tester yeni bir hata açar.
  2. Developer hatayı üzerine alır, sonra açıklama yazıp durumu "REJECTED" yapar.
  3. Admin aynı hatayı açar.
- **Beklenen sonuç:** Durum `REJECTED` olur, reddetme açıklaması durum geçmişinde görünür. Durum değiştirme formu hem developer hem admin için kaybolur, yerine "durum değişikliği yok" yazısı çıkar.

---

## 3. Hata raporu formu (`SimilarBugE2E`)

### Senaryo 3.1 – Benzer hata uyarısı ve "yine de kaydet"
- **Test:** `SimilarBugE2E.benzerBaslikGirilinceUyariCikarVeYineDeKaydetIleKaydedilir`
- **Ön koşul:** Demo verilerde "Kullanici giris ekraninda yanlis sifre girildiginde hata olusuyor" kaydı vardır.
- **Adımlar:**
  1. Tester yeni hata formunu açar.
  2. Başlığa "Giris ekraninda yanlis sifre girilince hata sayfasi geliyor" yazar, diğer alanları doldurup kaydeder.
  3. Uyarı çıkınca "Bu farklı bir hata, yine de kaydet" kutusunu işaretleyip tekrar kaydeder.
- **Beklenen sonuç:**
  - İlk denemede kayıt **yapılmaz**, "Benzer hata kayıtları bulundu" uyarısı ve benzer kaydın başlığı listelenir.
  - Kutu işaretlenip tekrar gönderilince hata kaydedilir, detay sayfası `OPEN` durumuyla açılır.

### Senaryo 3.2 – Eksik form gönderimi
- **Test:** `SimilarBugE2E.eksikFormGonderilinceAlanHatalariGosterilirVeKayitOlusmaz`
- **Adımlar:**
  1. Tester yeni hata formunu açar.
  2. Hiçbir alanı doldurmadan "Kaydet"e basar.
- **Beklenen sonuç:** Başlık, açıklama ve önem derecesi alanlarının altında hata mesajları görünür, kayıt oluşmaz.

---

## 4. Yetkilendirme (`AuthorizationE2E`)

### Senaryo 4.1 – Giriş yapmadan korumalı sayfa
- **Test:** `AuthorizationE2E.girisYapmadanKorumaliSayfaAcilmazGirisSayfasinaYonlendirilir`
- **Adımlar:** Giriş yapmadan `/projects` adresini aç.
- **Beklenen sonuç:** Sayfa açılmaz, kullanıcı giriş sayfasına yönlendirilir.

### Senaryo 4.2 – Tester yönetici sayfasına giremez
- **Test:** `AuthorizationE2E.testerAdminSayfasinaGirinceErisimEngellenir`
- **Adımlar:**
  1. `tester / test123` ile giriş yap.
  2. Menüde "Kullanıcılar" (admin) linkinin olmadığını kontrol et.
  3. Adres çubuğuna `/admin/users` yazarak sayfayı açmayı dene.
- **Beklenen sonuç:** Menüde admin linkleri görünmez. Adres elle yazılsa bile "Erişim engellendi" sayfası gelir.

### Senaryo 4.3 – Admin kullanıcı yönetimini açabilir
- **Test:** `AuthorizationE2E.adminKullaniciYonetimiSayfasiniAcabilir`
- **Adımlar:**
  1. `admin / admin123` ile giriş yap.
  2. Menüdeki "Kullanıcılar" linkine tıkla.
- **Beklenen sonuç:** `/admin/users` sayfası açılır, kullanıcı listesinde `developer` ve `tester` görünür.

---

## 5. Yorumlar (`CommentE2E`)

### Senaryo 5.1 – Hataya yorum ekleme (kural K28)
- **Test:** `CommentE2E.eklenenYorumHataSayfasindaYazarininAdiylaGorunur`
- **Adımlar:**
  1. Developer giriş yapar, demo hatalardan birini açar, yorum yazıp "Yorumu Gönder"e basar. Çıkış yapar.
  2. Hatayı raporlayan tester aynı hatayı açar ve cevap olarak kendi yorumunu yazar.
- **Beklenen sonuç:** Her yorum hata sayfasındaki listede kendi yazarının adıyla (`developer`, `tester`) görünür. Tester, developer'ın yorumunu da görür.

---

## 6. Hata listesini filtreleme (`BugFilterE2E`)

### Senaryo 6.1 – Metin, proje, durum ve önem derecesine göre filtreleme (kural K17)
- **Test:** `BugFilterE2E.hataListesiMetinProjeDurumVeOnemDerecesineGoreFiltrelenir`
- **Adımlar:**
  1. Admin ikinci bir proje oluşturur ve içine bir hata açar (durum OPEN, önem LOW).
  2. Hata listesini sırayla metne, projeye, duruma ve önem derecesine göre filtreler.
  3. Son olarak proje ve önem derecesi filtrelerini birlikte kullanır.
- **Beklenen sonuç:** Her filtrede sadece uyan hatalar listelenir, uymayanlar listeden kalkar. Hiçbir kayda uymayan filtrede "Filtreye uyan kayıt bulunamadı" yazısı çıkar.

---

## Senaryo – test eşleşme özeti

| No | Senaryo | Test sınıfı | Test metodu |
|---|---|---|---|
| 1.1 | Doğru bilgilerle giriş | LoginE2E | dogruSifreyleGirisYapilincaDashboardAcilir |
| 1.2 | Yanlış şifreyle giriş | LoginE2E | yanlisSifredeHataMesajiGosterilirVeGirisYapilmaz |
| 1.3 | Çıkış yapma | LoginE2E | cikisYapinceGirisSayfasinaDonulurVeKorumaliSayfaAcilmaz |
| 1.4 | Yeni kullanıcı kaydı | LoginE2E | yeniKullaniciKayitOlupGirisYapabilir |
| 2.1 | Hata yaşam döngüsü (açılış → kapanış) | BugLifecycleE2E | hataAcilistanKapanisaKadarTumYasamDongusu |
| 2.2 | Çözüm açıklamasız RESOLVED engeli | BugLifecycleE2E | developerCozumAciklamasiYazmadanResolvedYapamaz |
| 2.3 | Reddedilen hata kilitlenir | BugLifecycleE2E | developerHatayiReddederVeReddedilenHataninDurumuArtikDegistirilemez |
| 3.1 | Benzer hata uyarısı | SimilarBugE2E | benzerBaslikGirilinceUyariCikarVeYineDeKaydetIleKaydedilir |
| 3.2 | Eksik form | SimilarBugE2E | eksikFormGonderilinceAlanHatalariGosterilirVeKayitOlusmaz |
| 4.1 | Girişsiz erişim | AuthorizationE2E | girisYapmadanKorumaliSayfaAcilmazGirisSayfasinaYonlendirilir |
| 4.2 | Tester admin sayfasına giremez | AuthorizationE2E | testerAdminSayfasinaGirinceErisimEngellenir |
| 4.3 | Admin kullanıcı yönetimi | AuthorizationE2E | adminKullaniciYonetimiSayfasiniAcabilir |
| 5.1 | Hataya yorum ekleme | CommentE2E | eklenenYorumHataSayfasindaYazarininAdiylaGorunur |
| 6.1 | Hata listesini filtreleme | BugFilterE2E | hataListesiMetinProjeDurumVeOnemDerecesineGoreFiltrelenir |

Son çalıştırma: 14 testin 14'ü başarılı.
