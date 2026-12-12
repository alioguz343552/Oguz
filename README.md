# Ölü Şehir: Son Sığınak

Tarayıcıda çalışan, yukarıdan bakışlı (top-down) bir zombi hayatta kalma nişancı oyunu.
Tek bir `index.html` dosyası; kurulum, sunucu ya da internet gerektirmez. Görseller ve sesler
kodla üretilir.

## Oynamak

`index.html` dosyasını herhangi bir modern tarayıcıda açman yeterli (masaüstü veya telefon).

## Oyun

- **Dalgalar:** Her dalgada daha çok ve daha güçlü zombi gelir. Her 5. dalgada patron **Kasap** gelir: önce kükrer, sonra hücum eder. Duvara çarparsa bir süre sersemler.
- **Zombi türleri:**
  | Tür | Davranış |
  |---|---|
  | Yürüyen | Yavaş, kalabalık halinde gelir |
  | Koşucu | Hızlı ve kırılgan (2. dalgadan itibaren) |
  | Tükürgen | Uzaktan asit tükürür, yerde yakıcı gölcük bırakır (3+) |
  | Dev | Çok dayanıklı, sert vurur, kolay itilmez (4+) |
  | Şişkin | Yanına gelince patlar, öldürülünce de patlar, yanındaki zombileri de vurur (5+) |
  | Kasap | Patron: hücum saldırısı, büyük ganimet (5, 10, 15...) |
- **Silahlar:** Tabanca (sonsuz yedek), Makineli, Pompalı (8 saçma), Keskin Nişancı (6 düşmanı deler), el bombası.
- **Sığınak (mağaza):** Dalga aralarında altınla silah, mermi, ilk yardım, kevlar yelek, el bombası ve kalıcı geliştirmeler (azami can, hasar, hız) alınır.
- **Kombo:** Hızlı art arda öldürmeler skor çarpanını x5'e kadar yükseltir.
- **Atmosfer:** Karanlık şehir, el feneri konisi, karanlıkta parlayan gözler, namlu ve patlama ışıkları, yere kalıcı işlenen kan izleri, ekran sarsıntısı, sentezlenmiş sesler.
- Haritada her oyunda farklı yerleşim: binalar, park ağaçları, terk edilmiş arabalar, sandıklar. Zombiler engellerin etrafından yol bulur (akış alanı / BFS).
- Rekor tarayıcıda saklanır.

## Kontroller

| Masaüstü | Telefon |
|---|---|
| `W A S D` / ok tuşları: hareket | Sol başparmak: hareket |
| Fare: nişan, sol tık (basılı tut): ateş | Sağ başparmak: nişan al ve ateş et |
| `Shift`: koş (dayanıklılık harcar) | **KOŞ** düğmesi |
| `R`: şarjör değiştir | ⟳ |
| `1`–`4`, `Q`, fare tekerleği: silah | ⇄ |
| `G` / sağ tık: el bombası | 💣 |
| `Esc` / `P`: duraklat, `M`: ses | ❚❚ |

## Testler

Uçtan uca testler gerçek bir Chromium'da (Playwright) çalışır. Masaüstü ve mobil (iPhone 13
emülasyonu) senaryoları kapsar: hareket ve çarpışma, ateş/şarjör, isabet ve ganimet,
hasar ve zırh, el bombası, dalga bitişi ve mağaza alımları, seviye sınırları, silah değiştirme,
duraklatma, tüm zombi türleri ve patron, ~3 dakikalık otomatik oynanış, oyun sonu ve rekor,
dokunmatik çift çubuk kontrolü.

```bash
npm install playwright   # tarayıcı kurulu değilse: npx playwright install chromium
node tests/game.test.mjs
SHOTS=1 node tests/game.test.mjs   # ekran görüntülerini tests/shots/ içine kaydeder
```
