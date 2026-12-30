# Konum Seçici

Android için sahte konum uygulaması. Haritada seçtiğin nokta, Android'in
"sahte konum uygulaması" ayarı üzerinden telefonun konumu olur. Root gerekmez.

## Kullanım

1. Ayarlar > Telefon hakkında > "Yapım numarası"na 7 kez dokun.
2. Geliştirici seçenekleri > "Sahte konum uygulamasını seç" > Konum Seçici.
3. Uygulamada haritayı kaydırıp iğneyi istediğin yere getir, **Başlat**'a bas.
4. Gerçek konumuna dönmek için **Durdur**'a bas.

Uygulamalar konumun sahte olduğunu görebilir; bu uygulama bunu gizlemez.

## Derleme

Android SDK 35 ve JDK 17+ gerekir:

    ./gradlew assembleDebug

APK: `app/build/outputs/apk/debug/app-debug.apk`

Harita verisi © OpenStreetMap katkıcıları.
