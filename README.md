# Ok bulmacası çözücü

Oyunun ekran görüntüsündeki okları okur ve hangi sırayla çıkacaklarını gösterir. `index.html` dosyasını tarayıcıda aç; görüntü cihazdan çıkmaz.

- `cozucu.js`: görüntüden ızgarayı ve okları bulma, çözüm sırası
- `index.html`: arayüz
- `ornek.js`: örnek tahta (Seviye 21)

Çözüm yöntemi: önü boş olan ok çıkarılır, tahta güncellenir, tekrar edilir. Çıkan ok yalnızca yol açtığı için yanlış sıra seçilemez; çözüm varsa bulunur.

## Android uygulaması (`android/`)

Oyunun üstünde duran sürüm. ÇÖZ düğmesine dokununca ekranı okur, sıradaki 10 hamleyi oyunun üstüne çizer. Dokunuşta sıradaki hamleye hemen geçer; okun çıktığını arkada doğrular, tahta beklenenden farklıysa baştan okur. Oyuna kendisi dokunmaz; internet izni yoktur.

Derleme: `ANDROID_HOME=/yol/sdk android/derle.sh` (platform 34, build-tools 35). Çıktı: `android/cikti/ok-cozucu.apk`. İmza anahtarı `~/.ok-cozucu.keystore` dosyasında üretilir; güncellemenin eski sürümün üstüne kurulması için aynı anahtar gerekir.

Yeşil borular (yalnızca Android sürümü): sayılı ağızdan giren ok öbür uçtan çıkar; sayı kadar ok geçince boru kalkar. O zamana kadar gövdesi diğer okları engeller. Kural Seviye 60 görüntüsünden çıkarıldı.

Android sürümünde ayrıca: düğmede kalan ok sayısı, düğmeye uzun basınca menü (yeniden oku, bir hamle geri, ayarlar, kapat), yeni seviyeyi kendiliğinden çözme ve uygulama ekranında kalıcı ayarlar.
