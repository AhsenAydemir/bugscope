# BugScope kuralları

AI Agent bu listeye bakarak eksik testleri bulur ve senaryo yazar.
Uygulamaya yeni bir kural eklenirse buraya da eklenmelidir.

## Giriş ve kullanıcılar
- K1: Yanlış şifreyle giriş yapılamaz, hata mesajı gösterilir.
- K2: Giriş yapmadan proje, hata ve yönetim sayfaları açılamaz; giriş sayfasına yönlendirilir.
- K3: Kayıt olan herkes TESTER rolüyle başlar.
- K4: Aynı kullanıcı adı veya e-posta ile ikinci kez kayıt olunamaz.
- K5: Kayıt formunda kullanıcı adı en az 3, şifre en az 6 karakter olmalıdır.
- K6: Pasif yapılan kullanıcı giriş yapamaz.

## Yönetim
- K7: Kullanıcı ve proje yönetimi sayfalarını sadece ADMIN açabilir.
- K8: ADMIN kendi rolünü değiştiremez ve kendini pasif yapamaz.
- K9: Aynı isimde iki proje oluşturulamaz.
- K10: Proje adı en az 3 karakter olmalıdır.

## Hata raporu
- K11: Hata raporunu TESTER veya ADMIN oluşturur, DEVELOPER oluşturamaz.
- K12: Başlık (5-200 karakter), açıklama (en az 10 karakter), adımlar, beklenen sonuç, gerçekleşen sonuç ve önem derecesi zorunludur.
- K13: Benzer bir hata varsa uyarı gösterilir; kullanıcı "yine de kaydet" derse kayıt yapılır.
- K14: Aynı projede aynı başlıkla ikinci bir açık hata raporu oluşturulamaz ("yine de kaydet" dense bile).
- K15: TESTER sadece kendi hata raporlarını görür.
- K16: Proje üyesi olmayan TESTER ve DEVELOPER o projeyi göremez.
- K17: Hata listesi metin, proje, durum ve önem derecesine göre filtrelenebilir.

## Durum değişiklikleri
- K18: Yeni hata OPEN durumunda başlar. İzin verilen geçişler: OPEN → ASSIGNED veya REJECTED; ASSIGNED → IN_PROGRESS veya REJECTED; IN_PROGRESS → RESOLVED; RESOLVED → VERIFIED veya REOPENED; VERIFIED → CLOSED; REOPENED → IN_PROGRESS; CLOSED → REOPENED.
- K19: Hatayı DEVELOPER kendi üzerine alır, durum ASSIGNED olur.
- K20: IN_PROGRESS ve RESOLVED durumlarını sadece hataya atanmış DEVELOPER (veya ADMIN) seçebilir.
- K21: RESOLVED için çözüm açıklaması zorunludur.
- K22: VERIFIED, CLOSED ve çözülmüş hatayı REOPENED yapma işlemini sadece hatayı raporlayan TESTER (veya ADMIN) yapabilir.
- K23: Kapalı (CLOSED) hatayı sadece ADMIN yeniden açabilir.
- K24: Hatayı sadece DEVELOPER veya ADMIN reddedebilir (REJECTED). Reddedilen hatanın durumu artık değiştirilemez.
- K25: Her durum değişikliği durum geçmişinde görünür.

## Önem derecesi ve yorumlar
- K26: Önem derecesini DEVELOPER veya ADMIN değiştirir, TESTER değiştiremez.
- K27: Kapalı hatanın önem derecesi değiştirilemez.
- K28: Hatayı görebilen kullanıcı yorum yazabilir; yorum hata sayfasında yazarının adıyla görünür. Boş yorum gönderilemez.
