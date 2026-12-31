# Laf Asistanı

WhatsApp'ta ekrandaki son gelen mesajı okuyup ona uygun hazır cevaplar öneren Android uygulaması.
Seçilen cevabı mesaj kutusuna yazar, göndermez. İnternet izni yoktur; okunan mesajlar kaydedilmez.

- Kurulacak dosya: `apk/LafAsistani.apk` (Android 8.0 ve üstü)
- Cevap bankası: `app/src/main/assets/cevaplar.txt` (biçim dosyanın başında yazıyor)
- Eşleştirme: `Motor.kt`, WhatsApp ekranını okuma: `Ekran.kt`, balon ve panel: `AsistanServisi.kt`

Derleme: `gradle :app:testReleaseUnitTest :app:assembleRelease` (JDK 17+, Android SDK 35).
İmza anahtarı depoda tutulmaz; `imza/` klasöründe olmalıdır.
