# ÖLÜ HAT — Son Barikat

Android 10+ için 3D zombi savunma oyunu. Gece, yağmurlu bir sokakta barikatı zombi dalgalarına karşı savun.

![Oyun](screenshot.png)

## Kurulum
`OluHat.apk` dosyasını telefona indir, aç ve "Bilinmeyen kaynaklardan yükleme" iznini ver.

## Oynanış
- Ekranı kaydırarak nişan al. ATEŞ tuşuna basılı tutarken de kaydırabilirsin.
- ↻ şarjör değiştirir, 💣 el bombası atar, ⇄ silah değiştirir.
- Kafadan vuruş 2.6 kat hasar ve %50 fazla para verir.
- Dalga aralarında dükkandan silah, güçlendirme, barikat tamiri ve el bombası alınır.
- Her 5. dalgada **Kasap** gelir.

Zombi türleri: Yürüyen, Koşucu, Şişko (patlar), Zırhlı (kask düşene kadar kafa hasarı azdır), Kasap (boss).

## Derleme
```
./build.sh   # Android SDK build-tools 34 + platform 34 gerekir (ANDROID_HOME)
```
Oyun `game/` klasöründe (Three.js + WebGL). `android/` içindeki WebView kabuğuyla APK'ya paketlenir.
