# Kilo takibi

Kilo ve boyunu gir; yediklerinin kalorisi otomatik bulunur, adımların sayılır, suyunu işaretlersin. Uygulama tahmini aldığın ya da verdiğin kiloyu anlık gösterir ve hedef kilona göre günlük kalori hedefi hesaplar. Ekrandaki 3D erkek karakter yerinde döner (parmakla da çevrilir); vücudu boyuna ve kilona göre şekillenir, her gün kilona göre değişir.

Bölümler: **Bugün** (karakter; yanında bugün yürüdüğün mesafe, verdiğin kilo ve sokak haritası üzerinde yürüyüş rotan; kalori, adım, su, tartı), **Yemek** (öğünlere göre), **Hareket** (adım sayacı, yürüyüş), **Geçmiş** (kilo grafiği, son 7 gün, her günün adımı, mesafesi ve yakılan kalorisi), **Profil** (hedef, karakter görünümü, hatırlatmalar, yedekleme).

## Android'e kurma

1. Telefonda bu bağlantıyı aç ve dosyayı indir:
   https://github.com/alioguz343552/oguz/raw/claude/wonderful-pascal-3hnfus/apk/KiloTakibi.apk
2. İndirilenlerden `KiloTakibi.apk` dosyasına dokun, "Bilinmeyen uygulamalar" uyarısında izin ver ve **Yükle**'ye bas.
3. İlk açılışta **Fiziksel aktivite** izni ister: adım sayacı için izin ver.
4. Ana ekran widget'ı için ana ekranda boş bir yere basılı tut → Widget'lar → Kilo Takibi.

Kayıtlar telefonda saklanır. **Profil → Yedekleme**'den yedek dosyası al; uygulamayı silersen ya da telefon değiştirirsen ilk açılıştaki "yedeğimi geri yükle" ile geri getirebilirsin.

## Geliştirme

- `index.html`, `css/`, `js/`: uygulama (web). Tarayıcıda da çalışır.
  - `js/foods.js`: yemek kalori listesi ve miktar çözümleyici
  - `js/avatar3d.js`: 3D karakter (`vendor/three.min.js`, three.js 0.158, MIT lisansı); WebGL yoksa `js/avatar2d.js`
  - `models/`: gerçekçi insan modeli. [MakeHuman](https://github.com/makehumancommunity/makehuman) temel modeli, kilo şekilleri, iskeleti ve gözlerinden üretildi (CC0, serbest kullanım).
    Yeniden üretmek için: `python3 tools/build_human.py <makehuman>/makehuman/data` (Pillow gerekir).
    Model yüklenemezse basit 3D karakter gösterilir.
  - Rota haritası OpenStreetMap harita parçalarını kullanır (© OpenStreetMap katkıcıları); internet yoksa rota düz zemin üzerinde çizilir.
- `android/`: `index.html`'i içine alan Android uygulaması ve adım sensörü köprüsü.
- APK derlemek: `cd android && ./gradlew assembleRelease` (Android SDK gerekir).
  İmza için `android/keystore.properties` dosyası gerekir (depoda tutulmaz). Yoksa geçici bir test imzası kullanılır.
