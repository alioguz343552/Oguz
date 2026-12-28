# Oguz: grid trader botu

Kripto spot için kademeli alım botu. Fiyat düştükçe kademe kademe alır; her
pozisyonu komisyon sonrası **net 0,5 cent (0,005 USDT)** kâra ulaşınca satar.

**Gerçek emir göndermez.** Geçmiş veride test (backtest) ve canlı fiyatla sanal
işlem (paper) yapar. API anahtarı gerekmez.

## Kullanım

Python 3.11+ yeterli, ek paket yok.

```bash
python3 -m gridbot backtest 2026-09 2026-11                    # geçmişte test
python3 -m gridbot backtest 2026-09 2026-11 --maker-fee 0.001  # %0,1 komisyonla
python3 -m gridbot paper                                       # canlı fiyatla sanal işlem
python3 -m gridbot status                                      # sanal işlemin durumu
python3 -m unittest discover tests                             # testler
```

Ayarlar `config.toml` içinde. Sanal işlem durumu ve kayıtları `state/`
klasörüne yazılır; bot kapanıp açılınca kaldığı yerden devam eder. Sıfırdan
başlamak için oradaki `.json` dosyasını sil.

## Kurallar

- Sermaye 20 kademeye bölünür, kademeler fiyatın %10 altına kadar dizilir.
- Alım ve kâr satışı limit (maker) emir varsayılır; varsayılan komisyon %0'dır.
  Kendi borsanın oranını `maker_fee` ayarına yaz.
- Elde pozisyon yokken fiyat yükselirse kademeler de yukarı taşınır.
- Fiyat en alt kademenin %5 altına inerse her şey satılır ve bot durur.

## Backtest sonuçları (BTCUSDT, 1000 USDT, %0 maker komisyon)

| Dönem | Net 0,005 $ | Net 0,05 $ | Net 0,25 $ | Net 1 $ | Al-ve-tut |
|---|---|---|---|---|---|
| 2025-12 / 2026-02 | -%7,3 | -%0,6 | +%1,0 | +%1,9 | -%25,9 |
| 2026-03 / 2026-05 | -%2,3 | +%7,7 | +%10,2 | +%10,0 | +%10,0 |
| 2026-06 / 2026-08 | -%9,6 | -%9,1 | -%9,0 | -%9,7 | +%6,7 |
| 2026-09 / 2026-11 | -%7,7 | -%2,7 | -%1,1 | -%1,4 | -%24,1 |

0,5 cent hedefi dört dönemin dördünde de zarar etti: binlerce küçük kâr, tek
bir düşüşün zararını karşılamıyor.

Test varsayımları: mum içi fiyat sırası tahminidir ve emirler, fiyat seviyeyi
geçince tamamen dolmuş sayılır. Geçmiş sonuç geleceği garanti etmez.
