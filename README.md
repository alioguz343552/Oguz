# Cevap Asistanı

WhatsApp'ın üstünde baloncuk olarak duran, ücretsiz Android uygulaması. Ekrandaki sohbeti okur, telefonun içinde çalışan yapay zekâyla cevap önerir ve seçtiğin cevabı mesaj kutusuna yazar. **Göndermek her zaman sende.**

## Kurulum

Android 9 ve üzeri, 64 bit işlemci, 3 GB boş alan gerekir; en az 8 GB bellek önerilir.

1. APK'yı telefona kur.
2. Uygulamayı aç, Wi-Fi'a bağlıyken **İndir**'e dokun (bir kez, 2,5 GB). Hesap veya anahtar gerekmez.
3. **Erişilebilirlik ayarlarını aç** düğmesinden Cevap Asistanı'nı etkinleştir.
   Android 13 ve üzerinde "Kısıtlanmış ayar" uyarısı çıkarsa: Uygulama bilgisi → ⋮ → *Kısıtlanmış ayarlara izin ver*, sonra tekrar dene.

## Kullanım

- WhatsApp'ta bir sohbet aç, sağdaki baloncuğa dokun ve önerilerden birini seç.
- **Bu sohbette otomatik yaz** açıksa, o sohbet ekrandayken yeni mesaj geldiğinde cevap kutuya kendiliğinden yazılır. Kutuda yazı varsa veya eski mesajlara kaydırıldıysa dokunulmaz.

## Gizlilik

- Mesajlar telefondan çıkmaz ve kaydedilmez. İnternet yalnızca modeli indirmek için kullanılır.
- Android, servise yalnızca `com.whatsapp` ve `com.whatsapp.w4b` olaylarını iletir.

## Derleme

```
export ANDROID_HOME=/path/to/sdk   # ndk;27.2.12479018 ve cmake;3.31.6 kurulu olmalı
tools/build-engine.sh              # llama.cpp, bir kez
./gradlew testDebugUnitTest assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

- Model: Gemma 3 4B (`ai/gemma3:4B-Q4_K_M`, Docker Hub). Kullanımı [Gemma koşullarına](https://ai.google.dev/gemma/terms) tabidir.
- Motor: [llama.cpp](https://github.com/ggml-org/llama.cpp) (MIT), ayrı süreçte `127.0.0.1` üzerinde çalışır.
- WhatsApp ekranı, görünüm kimlikleriyle (`message_text`, `date`, `status`, `entry`…) okunur. Bir WhatsApp güncellemesinden sonra okuma bozulursa bakılacak yer `WhatsAppScreen.kt`.
