# BugScope – Unit (Birim) Test Senaryoları

Bu doküman, BugScope'un **iş kurallarını** tek tek test eden unit testleri listeler.
Unit testte sadece **bir sınıf** test edilir. O sınıfın ihtiyaç duyduğu diğer sınıflar (repository, diğer servisler)
**Mockito ile sahte (mock)** yapılır. Bu yüzden veritabanı, web sunucusu ve tarayıcı yoktur; testler çok hızlı çalışır.

## Test ortamı

| Konu | Açıklama |
|---|---|
| Araç | JUnit 5 + Mockito + AssertJ |
| Test edilen katman | `service` paketi (iş kuralları) |
| Veritabanı | Yok. Repository'ler mock'tur, "şunu döndür" diye biz söyleriz |
| Ortak test verisi | `TestData` sınıfı (sahte kullanıcı, proje, hata üretir) |
| Kod yeri | `src/test/java/com/bugscope/service/` (sınıf adları `...Test` ile biter) |
| Çalıştırma | `mvnw test` |

Toplam: **66 test, 7 test sınıfı.**

Kısaltmalar: **"Hata verir"** = test, metodun bir istisna (exception) fırlattığını kontrol eder.
**"Kaydedilmez"** = test, Mockito ile `save()` metodunun hiç çağrılmadığını kontrol eder (`verify(..., never())`).

---

## 1. Hata yaşam döngüsü kuralları (`BugWorkflowTest`) – 16 test

`BugWorkflow` sınıfı "bu durum değişikliğini bu kişi yapabilir mi?" sorusunu cevaplar. Veritabanına hiç dokunmaz.

| No | Senaryo | Başlangıç durumu / kim | Beklenen sonuç | Test metodu |
|---|---|---|---|---|
| 1.1 | Yeni rapor doğrudan VERIFIED yapılamaz | OPEN → VERIFIED, tester | Hata verir | openCannotGoToVerified |
| 1.2 | Developer atanmadan IN_PROGRESS yapılamaz | Atanmamış hata → IN_PROGRESS | Hata verir | inProgressRequiresAssignee |
| 1.3 | OPEN hata IN_PROGRESS'e atlayamaz | OPEN → IN_PROGRESS, developer | Hata verir | openCannotSkipToInProgress |
| 1.4 | Atanmış developer işe başlayabilir | ASSIGNED → IN_PROGRESS, atanan developer | Hata vermez | assignedDeveloperCanStartWork |
| 1.5 | Başka developer başlatamaz | ASSIGNED → IN_PROGRESS, atanmamış developer | Hata verir | otherDeveloperCannotStartWork |
| 1.6 | Tester RESOLVED yapamaz | IN_PROGRESS → RESOLVED, tester | Hata verir | testerCannotResolve |
| 1.7 | Çözülmemiş hata doğrulanamaz | IN_PROGRESS → VERIFIED, tester | Hata verir | unresolvedCannotBeVerified |
| 1.8 | Tester çözülen hatayı doğrular veya yeniden açar | RESOLVED → VERIFIED / REOPENED, tester | İkisi de hata vermez | testerCanVerifyOrReopenResolved |
| 1.9 | Developer kendi çözdüğünü doğrulayamaz | RESOLVED → VERIFIED, developer | Hata verir | developerCannotVerify |
| 1.10 | Doğrulanmayan hata kapatılamaz | RESOLVED → CLOSED, tester | Hata verir | notVerifiedCannotBeClosed |
| 1.11 | Doğrulanan hata kapatılabilir | VERIFIED → CLOSED, tester | Hata vermez | verifiedCanBeClosed |
| 1.12 | Kapalı hatayı tester/developer açamaz | CLOSED → REOPENED, tester ve developer | İkisi de hata verir | closedCannotBeReopenedByNormalUsers |
| 1.13 | Kapalı hatayı admin açabilir | CLOSED → REOPENED, admin | Hata vermez | adminCanReopenClosed |
| 1.14 | Reddetmeyi sadece developer/admin yapar | OPEN → REJECTED, tester / developer | Tester: hata verir, developer: vermez | onlyDeveloperOrAdminCanReject |
| 1.15 | Aynı duruma geçiş reddedilir | OPEN → OPEN, admin | Hata verir | sameStatusIsRejected |
| 1.16 | Ekrandaki seçenekler role göre değişir | RESOLVED hata: tester / developer; ASSIGNED hata: developer | Tester: VERIFIED, REOPENED. Developer: hiçbiri. ASSIGNED'da developer: IN_PROGRESS, REJECTED | allowedTargetsDependOnRole |

---

## 2. Hata kayıtları (`BugServiceTest`) – 9 test

| No | Senaryo | Girdi / durum | Beklenen sonuç | Test metodu |
|---|---|---|---|---|
| 2.1 | Tester geçerli rapor oluşturur | Tester, dolu form | Durum OPEN, raporlayan tester; durum geçmişine OPEN kaydı yazılır | testerCreatesBug |
| 2.2 | Aynı başlıklı açık hata varsa reddedilir | Projede aynı başlıkta aktif hata var | Hata verir, kaydedilmez | duplicateBugIsRejected |
| 2.3 | Developer rapor oluşturamaz | Developer, dolu form | Hata verir, kaydedilmez | developerCannotCreateBug |
| 2.4 | Proje üyesi olmayan hatayı göremez | Projeye üye olmayan kullanıcı | Hata verir | nonMemberCannotSeeBug |
| 2.5 | Developer hatayı üstüne alır | OPEN hata, developer kendini atar | Durum ASSIGNED, atanan developer, geçmişe yazılır | developerAssignsToSelf |
| 2.6 | Tester atama yapamaz | OPEN hata, tester atamaya çalışır | Hata verir, atanan boş kalır | testerCannotAssign |
| 2.7 | RESOLVED için çözüm açıklaması zorunlu | IN_PROGRESS hata, not sadece boşluk | Hata verir, durum IN_PROGRESS kalır | resolveRequiresNote |
| 2.8 | Geçerli durum değişikliği kaydedilir | IN_PROGRESS → RESOLVED, not "Null kontrolu eklendi" | Durum RESOLVED, not kaydedilir; geçmişe eski (IN_PROGRESS) ve yeni (RESOLVED) durum yazılır | validStatusChangeIsRecorded |
| 2.9 | Tester önem derecesini değiştiremez | Tester, önemi LOW yapmaya çalışır | Hata verir | testerCannotChangeSeverity |

---

## 3. Projeler ve üyelik (`ProjectServiceTest`) – 14 test

| No | Senaryo | Girdi / durum | Beklenen sonuç | Test metodu |
|---|---|---|---|---|
| 3.1 | Admin tüm projeleri görür | Admin | Tüm projeler gelir, "üye olduğu projeler" sorgusu çağrılmaz | adminSeesAllProjects |
| 3.2 | Diğerleri sadece üye olduğu projeleri görür | Developer | Sadece üye olduğu proje gelir, "tümü" sorgusu çağrılmaz | memberSeesOnlyOwnProjects |
| 3.3 | Üye projeyi açabilir | Projeye üye developer | Proje döner | memberCanOpenProject |
| 3.4 | Üye olmayan projeye erişemez | Üye olmayan tester | Hata verir | nonMemberCannotOpenProject |
| 3.5 | Olmayan proje | id = 99 | NotFoundException | missingProjectThrowsNotFound |
| 3.6 | Admin proje oluşturur | İsim baş/sonunda boşluklu "Mobil Uygulama" | Proje oluşur, boşluklar kırpılır | adminCreatesProject |
| 3.7 | Admin olmayan proje oluşturamaz | Developer | Hata verir, kaydedilmez | nonAdminCannotCreateProject |
| 3.8 | Aynı isimde ikinci proje olmaz | "Proje 1" zaten var | Hata verir, kaydedilmez | duplicateProjectNameIsRejected |
| 3.9 | Güncellemede başka projenin ismi alınamaz | Proje adını "Baska Proje" yapmak | Hata verir | updateRejectsNameOfAnotherProject |
| 3.10 | Kendi ismi korunarak güncelleme | Sadece açıklama değişir | Açıklama güncellenir, isim kontrolü yapılmaz | updateKeepsOwnName |
| 3.11 | Silme sırası doğru | Proje silinir | Önce yorumlar, sonra durum geçmişi, sonra hatalar, en son proje silinir (sıra `InOrder` ile kontrol edilir) | deleteRemovesChildRecordsFirst |
| 3.12 | Admin projeye tester ekler | Admin, tester'ı ekler | Tester proje üyesi olur | adminAddsTesterAsMember |
| 3.13 | Admin rolündeki kullanıcı üye yapılamaz | Admin kullanıcıyı eklemeye çalışmak | Hata verir, kaydedilmez | adminUserCannotBeAddedAsMember |
| 3.14 | Admin üye çıkarır | Admin, developer'ı çıkarır | Developer artık üye değil | adminRemovesMember |

---

## 4. Benzer hata tespiti (`SimilarBugServiceTest`) – 10 test

| No | Senaryo | Girdi | Beklenen sonuç | Test metodu |
|---|---|---|---|---|
| 4.1 | Türkçe karakter sadeleşir, ilk 4 harf kök olur | "Ödeme ekranı ÇÖKÜYOR" | {odem, ekra, hata} ("çöküyor" eş anlamlı olarak "hata"ya iner) | keywordsNormalizesTurkishAndTakesRoots |
| 4.2 | Eş anlamlılar aynı köke iner | login/giriş, password/şifre, page/sayfa, error/hata | Her çift aynı sonucu verir | synonymsAreMappedToSameRoot |
| 4.3 | Anlamsız ve kısa kelimeler atılır | "ve ile bir ok ab giris" | Sadece {giri} | stopWordsAndShortWordsAreIgnored |
| 4.4 | Boş metin | null, "   " | Boş küme | nullTextGivesEmptySet |
| 4.5 | Jaccard benzerliği | {a,b,c} ve {b,c,d} | 2 ortak / 4 toplam = 0.5; aynı küme 1.0; hiç ortak yok 0.0 | similarityIsJaccard |
| 4.6 | Farklı kelimelerle yazılsa da bulunur | Kayıtlı: "Giriş ekranında hata / Yanlış parola..."; yeni: "Login page crash / Wrong password" | Kayıtlı hata benzer olarak bulunur | findsSimilarBugWithSynonyms |
| 4.7 | Eşiğin (%30) altı listelenmez | Kayıtlı: "Rapor PDF indirilemiyor"; yeni: "Login ekrani acilmiyor" | Boş liste | bugsBelowThresholdAreNotReturned |
| 4.8 | En benzer en üstte | Biri çok, biri az benzer iki kayıt | Çok benzer olan önce gelir | resultsAreSortedBySimilarity |
| 4.9 | En fazla 5 sonuç | 7 tane aynı başlıklı kayıt | 5 sonuç döner | returnsAtMostFiveResults |
| 4.10 | Anlamlı kelime yoksa sorgu atılmaz | "ve bir" / "ile" | Boş liste, repository hiç çağrılmaz | emptyInputDoesNotQueryRepository |

---

## 5. Yorumlar (`CommentServiceTest`) – 6 test

| No | Senaryo | Girdi / durum | Beklenen sonuç | Test metodu |
|---|---|---|---|---|
| 5.1 | Raporlayan tester kendi raporuna yorum yazar | Başı/sonu boşluklu yorum | Yorum kaydedilir, boşluklar kırpılır, yazar ve hata doğru | reporterCanComment |
| 5.2 | Developer erişebildiği hataya yorum yazar | Developer | Yorum kaydedilir | developerCanComment |
| 5.3 | Tester başkasının raporuna yorum yazamaz | Başka tester | Hata verir, kaydedilmez | otherTesterCannotComment |
| 5.4 | Boş yorum kaydedilmez | "   " ve null | İkisi de hata verir, kaydedilmez | blankCommentIsRejected |
| 5.5 | Erişimi olmayan yorum yazamaz | Hataya erişimi olmayan kullanıcı (BugService engeller) | Hata verir, kaydedilmez | noAccessToBugMeansNoComment |
| 5.6 | Yorumlar eskiden yeniye gelir | İki yorum | Repository'den gelen sırayla döner | getCommentsDelegatesToRepository |

---

## 6. Dashboard istatistikleri (`DashboardServiceTest`) – 6 test

| No | Senaryo | Girdi | Beklenen sonuç | Test metodu |
|---|---|---|---|---|
| 6.1 | Sayılar doğru hesaplanır | 6 hata: OPEN-kritik, IN_PROGRESS, RESOLVED-kritik, VERIFIED, CLOSED, REJECTED | Toplam 6, açık 2, doğrulama bekleyen 1, doğrulanmış 2, aktif kritik 1 | countsAreCorrect |
| 6.2 | Dağılımlar doğru | Farklı önem/durum/proje | Her değerin sayısı doğru; hiç olmayan değerler 0 görünür | distributionsAreCorrect |
| 6.3 | Developer performansı | developer: 3 atanmış, 2 çözülmüş; diğer developer: 1 atanmış, 0 çözülmüş | %67 ve %0 (2/3 yuvarlanır) | developerPerformance |
| 6.4 | Hiç hata yoksa | Boş liste | Tüm sayılar 0, sıfıra bölme hatası olmaz | emptyDashboard |
| 6.5 | Son hatalar en fazla 8 | 10 hata | İlk 8'i gösterilir | recentIsLimitedToEight |
| 6.6 | Sadece görülebilen hatalar sayılır | Tester | Sadece tester'ın görebildiği hata sayılır (toplam 1) | usesOnlyVisibleBugsOfActor |

---

## 7. Kullanıcılar (`UserServiceTest`) – 5 test

| No | Senaryo | Girdi | Beklenen sonuç | Test metodu |
|---|---|---|---|---|
| 7.1 | Kayıt olan TESTER olur, şifresi şifrelenir | Kullanıcı "ayse", e-posta "Ayse@Test.com", şifre "gizli123" | Rol TESTER, şifre şifrelenmiş hali, e-posta küçük harfe çevrilir | registerCreatesTesterWithEncodedPassword |
| 7.2 | Aynı kullanıcı adıyla ikinci hesap olmaz | "ayse" zaten var | Hata verir, kaydedilmez | duplicateUsernameIsRejected |
| 7.3 | Aynı e-postayla ikinci hesap olmaz | E-posta zaten var | Hata verir, kaydedilmez | duplicateEmailIsRejected |
| 7.4 | Admin olmayan rol değiştiremez | Tester, birini ADMIN yapmaya çalışır | Hata verir | nonAdminCannotChangeRole |
| 7.5 | Admin olmayan kullanıcıyı pasif yapamaz | Developer | Hata verir | nonAdminCannotDeactivate |

---

## Özet

| Test sınıfı | Test edilen konu | Test sayısı |
|---|---|---|
| BugWorkflowTest | Durum geçiş kuralları ve rol yetkileri | 16 |
| ProjectServiceTest | Proje görünürlüğü, oluşturma, silme, üyelik | 14 |
| SimilarBugServiceTest | Benzer hata tespiti (anahtar kelime + Jaccard) | 10 |
| BugServiceTest | Hata oluşturma, atama, durum değişikliği | 9 |
| CommentServiceTest | Yorum yazma kuralları | 6 |
| DashboardServiceTest | Dashboard sayıları ve yüzdeler | 6 |
| UserServiceTest | Kayıt ve kullanıcı yönetimi | 5 |
| **Toplam** | | **66** |

Sonuçlar `mvnw test` çıktısında, Jenkins'teki "Unit Test" aşamasında ve `target/surefire-reports/` klasöründe görülür.
