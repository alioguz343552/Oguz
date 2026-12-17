# Yorum Simülasyon Laboratuvarı (YSL)

Yerel, kapalı devre bir **yorum üretim, otomasyon ve analiz** test ortamı. Sanal
profiller, yerel test işletmeleri için Türkçe yorumlar üretir; görev kuyruğu,
zamanlayıcı, canlı durum ekranı ve tekrar/benzerlik analizi sunar.

> **Kapsam:** Sistem hiçbir dış servise bağlanmaz. Google veya başka bir
> platformda hesap oluşturmaz, yorum göndermez, gerçek kişileri taklit etmez.
> Profiller `Sim-` önekiyle, yorumlar arayüzde "Simülasyon" etiketiyle
> işaretlenir ve dışa aktarma özelliği yoktur. Kullanım alanı: yorum moderasyonu /
> tekrar tespiti algoritmalarını test etmek, kuyruk ve zamanlama mantığını
> denemek, sentetik veriyle panel ve analiz geliştirmek.

## Kurulum ve çalıştırma

```bash
python3 -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
uvicorn app.main:app --port 8000
```

Tarayıcıda: http://localhost:8000 — API dokümanı: http://localhost:8000/docs

İlk açılışta 5 test işletmesi ve 12 sentetik profil otomatik oluşturulur.

### Ortam değişkenleri

| Değişken | Varsayılan | Açıklama |
|---|---|---|
| `YSL_DATA_DIR` | `./data` | SQLite dosyasının klasörü |
| `YSL_DB_PATH` | `$YSL_DATA_DIR/lab.db` | Veritabanı yolu |
| `YSL_WORKERS` | `2` | Eşzamanlı görev işçisi sayısı |
| `YSL_DUP_THRESHOLD` | `0.55` | Tekrar sayılma benzerlik eşiği (0–1) |

## Özellikler

**Bot yönetim paneli** — sanal profil oluşturma/düzenleme/silme, toplu sentetik
profil üretimi, kişilik (dengeli, coşkulu, eleştirel, kısa-net, detaycı, aile),
puan eğilimi (−2…+2), yazım uzunluğu, aktif/pasif durumu, profil başına yorum geçmişi.

**Yorum motoru** (`app/generator.py`) — kategoriye özgü konu sözlükleri
(restoran, kafe, otel, kuaför, oto servis, market, klinik, spor salonu), 1–5
yıldız, olumlu/olumsuz/nötr/karışık senaryolar, kısa/orta/uzun hedefleri,
kişiliğe göre giriş-kapanış kalıpları ve duygu geçişine göre bağlaç seçimi.

**Tekrar tespiti** (`app/similarity.py`) — Türkçe karakter normalizasyonu,
karakter 4-gram + kelime Jaccard benzerliği. Üretimde metin, aynı işletmenin
mevcut yorumlarıyla karşılaştırılır; eşik aşılırsa 6 denemeye kadar yeniden
üretilir, yine aşılırsa yorum "tekrar" olarak işaretlenir.

**Otomasyon motoru** (`app/engine.py`) — asyncio görev kuyruğu, çoklu işçi,
başlat / beklet / devam / durdur, zamanlanmış görevler, birden çok işletmeye
dengeli dağıtım, aynı profilin aynı işletmeye tekrar yazmaması, art arda hata
eşiğiyle otomatik sonlandırma, yeniden başlatmada yarım kalan görevleri kurtarma,
tüm olayların `logs` tablosuna kaydı ve SSE ile canlı yayını (`/api/events`).

**Arayüz** — koyu premium tema, KPI kartları, bağımlılıksız SVG grafikler
(yıldız dağılımı, dakika başına üretim, işletme başına yorum, duygu/uzunluk),
canlı akış, görev ilerleme çubukları, filtrelenebilir yorum listesi, üretim
önizleme, metin karşılaştırma ve toplu tekrar taraması.

## Mimari

```
app/
  config.py      ortam ayarları
  db.py          SQLite şeması ve erişim yardımcıları
  generator.py   Türkçe yorum üretimi
  similarity.py  benzerlik / tekrar tespiti
  engine.py      kuyruk, işçiler, zamanlayıcı, olay yolu
  main.py        FastAPI REST + SSE + statik arayüz
  static/        index.html, style.css, app.js
tests/           pytest testleri
```

## Testler

```bash
pytest -q
```
