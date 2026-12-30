# Cevap Asistanı

WhatsApp'ın üstünde baloncuk olarak duran, ücretsiz Android uygulaması. Sohbeti okur, ücretsiz yapay zekâyla (Gemini, yedekte Groq) cevap önerir ve seçtiğini mesaj kutusuna yazar. **Göndermek her zaman sende.**

## Kurulum

Android 9 ve üzeri gerekir.

1. APK'yı telefona kur.
2. **Erişilebilirlik ayarlarını aç** düğmesinden Cevap Asistanı'nı etkinleştir.
   Android 13 ve üzerinde "Kısıtlanmış ayar" uyarısı çıkarsa: Uygulama bilgisi → ⋮ → *Kısıtlanmış ayarlara izin ver*, sonra tekrar dene.
3. [Gemini](https://aistudio.google.com/apikey) için ücretsiz anahtar al (istersen yedek olarak [Groq](https://console.groq.com/keys) da), uygulamaya yapıştır, **Kaydet ve dene**'ye dokun. Anahtar yoksa yalnızca hazır cevaplar çıkar.

## Kullanım

- WhatsApp'ta bir sohbet aç, sağdaki baloncuğa dokun ve önerilerden birini seç.
- Öneriler, senin o kişiye nasıl yazdığına göre şekillenir; küçük harfle ve noktalamasız (soru işareti hariç) yazılır.
- Uygulamada kendi hazır cevaplarını ekleyebilirsin. Her satır: `adres, konum = Merkez Mah. No 5 | Konum atıyorum`. Bunlar yerleşik cevaplardan önce gelir.
- **Selam, teşekkür gibi mesajlara otomatik yaz** açıksa, o sohbet ekrandayken baştan sona selam, hâl hatır, teşekkür veya kutlama olan mesajların ve kendi eklediğin kelimelerin cevabı kutuya kendiliğinden yazılır. Başka mesajda bir şey yazılmaz. Sen göndermeden yeni mesaj gelirse otomatik yazılan cevap güncellenir veya silinir. Kutuda yazı varsa veya eski mesajlara kaydırıldıysa dokunulmaz.
- Kartın üstündeki **Anladığım** satırı, yapay zekânın sohbeti nasıl anladığını gösterir. Ana model cevap veremezse hangi yedek modelin neden kullanıldığı da yazar.
- **Yapay zekâdan başka cevap iste** yeni öneriler getirir. İnternet yoksa veya ücretsiz sınır dolduysa hazır cevaplar çıkar.

## Gizlilik

- Baloncuğa dokunulduğunda o sohbetin en çok son 30 mesajı saatleriyle birlikte Gemini'ye, o cevap veremezse Groq'a gönderilir (anahtarı girilmeyene gönderilmez); kişi adı gönderilmez. Yanında, kayıtlı mesajlarından hesaplanan yazım özeti (ortalama uzunluk, emoji sıklığı) de gider. Dokunulmadan hiçbir şey gönderilmez.
- Baloncuğa dokunulan sohbetlerin son 200 mesajı uygulamanın kendi klasöründe tutulur, yedeklenmez ve uygulamadan silinebilir.
- Gemini'nin ücretsiz sürümünde Google, gönderilen mesajları ürünlerini geliştirmek için kullanabilir. İstemiyorsan yalnızca Groq anahtarı gir.
- Groq'un saklamaması için hesabın [Data Controls](https://console.groq.com/settings/data-controls) ayarından Zero Data Retention açılmalıdır.
- Android, servise yalnızca `com.whatsapp` ve `com.whatsapp.w4b` olaylarını iletir.

## Derleme

```
export ANDROID_HOME=/path/to/sdk
./gradlew testDebugUnitTest assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

WhatsApp ekranı, görünüm kimlikleriyle (`message_text`, `date`, `status`, `entry`…) okunur. Bir WhatsApp güncellemesinden sonra okuma bozulursa bakılacak yer `WhatsAppScreen.kt`.
