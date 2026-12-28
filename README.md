# Cevap Asistanı

WhatsApp'ın üstünde baloncuk olarak duran Android uygulaması. Ekrandaki sohbeti okur, Claude ile cevap önerir ve seçtiğin cevabı mesaj kutusuna yazar. **Göndermek her zaman sende.**

## Kurulum

1. APK'yı telefona kur (Android 8 ve üzeri).
2. Uygulamayı aç, [Claude Console](https://console.anthropic.com)'dan aldığın API anahtarını yaz, **Kaydet ve dene**'ye dokun. API kullanımı ücretlidir.
3. **Erişilebilirlik ayarlarını aç** düğmesinden Cevap Asistanı'nı etkinleştir.
   Android 13 ve üzerinde "Kısıtlanmış ayar" uyarısı çıkarsa: Uygulama bilgisi → ⋮ → *Kısıtlanmış ayarlara izin ver*, sonra tekrar dene.

## Kullanım

- WhatsApp'ta bir sohbet aç, sağdaki baloncuğa dokun ve üç öneriden birini seç.
- **Bu sohbette otomatik yaz** açıksa, o sohbet ekrandayken yeni mesaj geldiğinde cevap kutuya kendiliğinden yazılır. Kutuda yazı varsa dokunulmaz.

## Gizlilik

- Baloncuğa dokununca (veya otomatik yazma açıkken yeni mesaj gelince) ekranda görünen mesajlar ve kişi adı Anthropic API'ye gönderilir.
- Android, servise yalnızca `com.whatsapp` ve `com.whatsapp.w4b` olaylarını iletir. Mesajlar telefona kaydedilmez.
- API anahtarı Android Keystore ile şifrelenir.

## Derleme

```
./gradlew testDebugUnitTest assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

WhatsApp ekranı, görünüm kimlikleriyle (`message_text`, `date`, `status`, `entry`…) okunur. Bir WhatsApp güncellemesinden sonra okuma bozulursa bakılacak yer `WhatsAppScreen.kt`.
