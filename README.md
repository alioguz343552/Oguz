# Gol Ortalaması

Flashscore'un üzerinde açılan, ekrandaki maç skorlarını okuyup gol ortalaması hesaplayan Android uygulaması.
Kotlin, sade View'lar, kütüphane yok. İnternet izni yoktur.

## Kullanım
1. Uygulamayı aç, erişilebilirlik ayarlarından "Gol Ortalaması" servisini etkinleştir.
   Android "kısıtlanmış ayar" derse: Uygulama bilgisi → ⋮ → Kısıtlanmış ayarlara izin ver.
2. Flashscore'da maçın H2H sekmesini aç, GOL düğmesine dokun ve listeyi yavaşça kaydır.
3. Skorlar okunamazsa "Rapor" ile ekran yapısını paylaş veya "Elle" sekmesinden gir.

## Hesap
- Takım: son 5 / son 10 / tüm maçlarda attığı, yediği, maç başı toplam, 1.5 Üst, 2.5 Üst, KG Var.
- Beklenen gol: takımın attığı ile rakibin yediği ortalamanın ortası.

## Derleme
`./gradlew testDebugUnitTest assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
