# Oguz

**Akıl hocam**: o anki durumunu yazdığın, seninle arkadaş gibi konuşan ve anlattıklarını hatırlayan telefon uygulaması.

Tek dosya: `index.html`. claude.ai üzerinde artifact olarak yayınlanır; `sample` (cevaplar), `db` ve `user` (kişiye özel kayıt), `ui` yeteneklerini kullanır. Dosyayı doğrudan tarayıcıda açarsan ekran görünür ama cevap gelmez ve sohbet kaydedilmez.

Arkadaşın karakteri ve sınırları `index.html` içindeki `RULES` metnindedir.

## Android

`android/` klasörü, sayfayı telefondaki Claude oturumuyla açan küçük bir APK üretir. Derlemek için `android/build.sh` dosyasındaki açıklamaya bak.
