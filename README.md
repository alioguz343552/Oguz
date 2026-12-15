# 💗 Yanımda

Uzakta olsanız da her an birlikte hissetmeniz için iki kişilik özel bir uygulama.
**iPhone** ve **Android**'de aynı şekilde çalışır (PWA: ana ekrana eklenip uygulama gibi açılır, mağaza gerekmez).

## Özellikler

| | |
|---|---|
| ♥ **Dokunuş** | Kalbe dokun, onun ekranında kalpler uçuşsun, telefonu titresin: "seni düşünüyor". |
| 🫂 **Uzaktan sarılma** | İkiniz aynı anda kalbe basılı tutunca ekran ikinizde de parlar, kalp atışı gibi titrer. |
| 🟢 **Şu an burada** | Onun uygulamada olup olmadığını ve en son ne zaman baktığını görürsün. |
| 🥰 **Ruh hali ve durum** | "Seni özledim", "Yorgunum", "Kahve molası ☕" gibi anlık paylaşımlar. |
| ✉ **Notlar ve fotoğraflar** | Sadece ikinize özel mesajlaşma, "yazıyor…" göstergesi, okunmamış rozeti. |
| ❓ **Günün sorusu** | Her gün yeni bir soru. Onun cevabını görmek için önce sen cevaplarsın; cevaplar arşivde birikir. |
| 📅 **Sayaçlar** | Kaç gündür birlikte olduğunuz ve bir sonraki buluşmaya kalan süre. |

## Hemen deneme (kurulumsuz demo)

```bash
cd app && python3 -m http.server 8000
```
Tarayıcıda `http://localhost:8000` adresini **iki ayrı sekmede** açın. Biri "Yeni bağ oluştur", diğeri o kodla "Katıl" desin.
Demo modunda veriler sadece o tarayıcıda kalır.

## Gerçek kullanım için kurulum (ücretsiz, ~10 dk)

1. https://console.firebase.google.com → **Proje ekle** (Analytics gerekmez).
2. **Authentication → Sign-in method → Anonymous** → Etkinleştir.
3. **Firestore Database → Create database** (production mode, `europe-west` bölgesi).
4. **Proje ayarları → Genel → Uygulamalarınız → Web (</>)** ile bir web uygulaması ekleyin, çıkan `firebaseConfig` değerlerini `app/config.js` içine yapıştırın.
5. Yayınlayın (Firebase Hosting ücretsiz, HTTPS verir):
   ```bash
   npm i -g firebase-tools
   firebase login
   firebase use --add          # projenizi seçin
   firebase deploy             # hem siteyi hem firestore.rules'u yükler
   ```
   Size `https://<proje>.web.app` adresi verilir.

## Telefonlara kurulum

- **Sen (Android):** Chrome ile adresi aç → menü ⋮ → **Uygulamayı yükle**.
- **O (iPhone):** **Safari** ile adresi aç → Paylaş ⬆️ → **Ana Ekrana Ekle** → ana ekrandaki simgeden aç.
- Biriniz **Yeni bağ oluştur** der, çıkan 8 haneli kodu diğerine gönderir, o da **Katıl** der. Bitti 💞
- Ayarlar'dan başlangıç gününüzü ve bir sonraki buluşmayı girin, bildirimlere izin verin.

## Bilinmesi gerekenler

- **Gizlilik:** Her cihaz anonim bir hesapla girer. Firestore kuralları (`firestore.rules`) bağa sadece iki üyenin erişmesine izin verir; bağ iki kişi olunca başkası katılamaz.
- **Titreşim:** Android'de çalışır. iPhone'da tarayıcılar titreşime izin vermediği için görsel efekt gösterilir.
- **Bildirimler:** Uygulama açıkken veya arka plana yeni alınmışken bildirim gösterir. Uygulama tamamen kapalıyken de bildirim (push) almak için bir sonraki adım Firebase Cloud Messaging + Cloud Functions eklemektir (Blaze planı gerektirir, bu kullanımda pratikte ücretsiz kalır).
- **Cihaz değişimi:** Anonim hesap cihaza bağlıdır. Tarayıcı verisi silinirse veya telefon değişirse aynı bağa yeniden katılınamaz; yeni bağ oluşturmanız gerekir.

## Dosyalar

```
app/index.html          giriş sayfası
app/app.js              arayüz ve özellikler
app/backend.js          Firebase (gerçek) ve demo arka ucu
app/config.js           Firebase ayarlarınız
app/sw.js               çevrimdışı önbellek ve bildirimler
firestore.rules         veritabanı güvenlik kuralları
firebase.json           Firebase Hosting ayarı
```
