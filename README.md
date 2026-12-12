# 💞 Yan Yana

Ayrı yerlerdeyken bile yan yana hissetmek için iki kişilik bir web uygulaması.
iPhone ve Android'de çalışır: Safari/Chrome'da açıp **Ana Ekrana Ekle** dediğinizde normal bir uygulama gibi açılır.

## Neler var?
- **Şu an burada mı?** — Sevgilinin uygulamayı açık tutup tutmadığını canlı görürsün (yeşil nokta), değilse "15 dk önce buradaydı".
- **Kalbe dokun** — Ona anında "seni düşünüyorum" gider; onun ekranında büyük bir kalp belirir.
- **Kalbi basılı tut** — İkiniz aynı anda basılı tutarsanız kalp parlar ve atar: *"Şu an el elesiniz 🤝"*.
- **Ruh hali** — 🥰 😴 💼 🥺 ya da kendi cümlen ("toplantıdayım, akşam ararım").
- **Onun saati**, **bugün seni kaç kez düşündü**, **kaç gündür birliktesiniz**, **buluşmaya geri sayım**.
- **Mesajlaşma** — "yazıyor…" göstergesiyle.
- **Ortak notlar** — Gitmek istediğiniz yerler, birlikte yapacaklarınız.

## Kurulum (bir kez, ~10 dakika, ücretsiz)

### 1) Firebase veritabanı
1. https://console.firebase.google.com → **Proje ekle** → ad: `yanyana` (Analytics gerekmez).
2. Sol menü **Build → Realtime Database → Create database** → konum: *europe-west1* → **Start in locked mode**.
3. **Rules** sekmesine `database.rules.json` dosyasının içeriğini yapıştır → **Publish**.
4. Proje ayarları (⚙️) → **Your apps → Web (</>)** → uygulamayı kaydet → çıkan `firebaseConfig` nesnesini kopyala.
5. `config.js` dosyasında `window.FIREBASE_CONFIG = null;` satırını şuna çevir:
   ```js
   window.FIREBASE_CONFIG = { apiKey: "...", authDomain: "...", databaseURL: "...", projectId: "...", appId: "..." };
   ```
   `databaseURL` mutlaka olmalı (Realtime Database sayfasının üstündeki adres).

### 2) Yayınla (internete koy)
En kolayı: https://app.netlify.com/drop → bu klasörü sürükle-bırak → sana `https://...netlify.app` adresi verir.
(Alternatif: depo herkese açıksa GitHub → Settings → Pages → Branch seç.)

### 3) Telefonlara ekle
- **iPhone:** Safari'de adresi aç → Paylaş ⬆️ → **Ana Ekrana Ekle**.
- **Android:** Chrome'da aç → ⋮ → **Ana ekrana ekle**.
- İkiniz de adınızı ve **aynı ortak kodu** girin (tahmin edilmesi zor bir şey seçin, örn. `ay-isigi-1407-kahve`).

## Bilinmesi gerekenler
- Kod, ikinizin "odası"dır: kodu bilen herkes içeri girebilir, o yüzden kimseyle paylaşmayın.
- iPhone titreşim desteklemez; kalp ve ekran animasyonu yine çalışır.
- Uygulama kapalıyken bildirim gelmez (sonraki adımda push bildirimi eklenebilir).
- Firebase ayarı girmeden açarsan **demo modu** çalışır (sadece aynı tarayıcıdaki sekmeler arasında) — denemek için.
