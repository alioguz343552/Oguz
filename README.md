# Kilo takibi

Kilo ve boyunu gir, gün içinde yediklerini ve yürüyüşlerini kaydet. Uygulama adımlarını sayar ve tahmini aldığın ya da verdiğin kiloyu anlık gösterir. Ekrandaki erkek karakter yerinde 360 derece döner; vücudu boyuna ve kilona göre şekillenir, her gün kilona göre değişir.

## Android'e kurma

1. Telefonda bu bağlantıyı aç ve dosyayı indir:
   https://github.com/alioguz343552/oguz/raw/claude/wonderful-pascal-3hnfus/apk/KiloTakibi.apk
2. İndirilenlerden `KiloTakibi.apk` dosyasına dokun.
3. "Bilinmeyen uygulamalar" uyarısı çıkarsa tarayıcına izin ver ve **Yükle**'ye bas.
4. Uygulama ilk açılışta **Fiziksel aktivite** izni ister: adım sayacı için izin ver.

Adımları telefonun kendi adım sensörü sayar; uygulama kapalıyken de sayılır (yaklaşık 15 dakikada bir kaydedilir).
Kayıtlar telefonda saklanır. Uygulamayı silersen kayıtlar da silinir; yeni sürümü eskisinin üstüne kurabilirsin.

## Geliştirme

- `index.html`: uygulamanın tamamı (web). Tarayıcıda da çalışır.
- `android/`: `index.html`'i içine alan Android uygulaması ve adım sensörü köprüsü.
- APK derlemek: `cd android && ./gradlew assembleRelease` (Android SDK gerekir).
  İmza için `android/keystore.properties` dosyası gerekir (depoda tutulmaz). Yoksa geçici bir test imzası kullanılır.
