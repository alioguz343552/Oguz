# Gol Ortalaması

Flashscore'un üzerinde açılan, maç sayfasındaki verileri okuyup maç raporu çıkaran Android uygulaması.
Kotlin, sade View'lar. Tek kütüphane: ML Kit yazı tanıma (telefonun içinde çalışır). İnternet izni yoktur.

## Kullanım
1. Uygulamayı aç, erişilebilirlik ayarlarından "Gol Ortalaması" servisini etkinleştir.
   Android "kısıtlanmış ayar" derse: Uygulama bilgisi → ⋮ → Kısıtlanmış ayarlara izin ver.
2. Flashscore'da maçı aç, GOL düğmesine dokun.
3. "Topla" açıkken PUAN DURUMU (Genel, İç saha, Dış saha, Form), H2H ve İstatistikler sekmelerini gez.
4. "Rapor"a bas.

## Okuma
Önce Flashscore'un verdiği yazılar okunur. Skor veya tablo çıkmazsa (Android 11+) ekran görüntüsünden okunur.
Bir değer ancak art arda iki okumada görülürse kabul edilir. "Tanı" ekranın yapısını paylaşır.

## Hesap
- Kaynak başına gol: takımın attığı ile rakibin yediği ortalamanın ortası.
- Ağırlıklar: iç/dış saha %40, form %25, genel %20, H2H son 5 maç %15. Eksik kaynak varsa kalanlara dağıtılır.
- Olasılıklar Poisson dağılımından. Maç istatistikleri tahmine katılmaz, ayrıca gösterilir.

## Derleme
`./gradlew testDebugUnitTest assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
