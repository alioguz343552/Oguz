"""Türkçe yorum üretim motoru.

Kural tabanlı, olasılıksal bir doğal dil üreticisidir: kategoriye özgü konu
(aspect) sözlükleri, puana göre duygu düzeyi, profil kişiliğine göre giriş /
kapanış kalıpları ve uzunluk hedefi birleştirilerek cümle kurulur. Dış servise
bağlanmaz; tamamen yerel ve deterministik olarak tohumlanabilir.
"""
from __future__ import annotations

import random
from dataclasses import dataclass

CATEGORIES = {
    "restoran": "Restoran",
    "kafe": "Kafe",
    "otel": "Otel",
    "kuafor": "Kuaför / Berber",
    "oto_servis": "Oto Servis",
    "market": "Market",
    "klinik": "Klinik",
    "spor": "Spor Salonu",
}

PERSONAS = {
    "dengeli": "Dengeli",
    "coskulu": "Coşkulu",
    "elestirel": "Eleştirel",
    "kisa_net": "Kısa ve Net",
    "detayci": "Detaycı",
    "aile": "Aile Odaklı",
}

LENGTHS = {"kisa": (1, 2), "orta": (3, 4), "uzun": (5, 7)}

# Duygu düzeyleri: 1=çok kötü, 2=kötü, 3=orta, 4=iyi, 5=çok iyi
SENTIMENT_OF = {1: "olumsuz", 2: "olumsuz", 3: "notr", 4: "olumlu", 5: "olumlu"}

# ---------------------------------------------------------------------------
# Kategoriye özgü konular. Her konu için puan düzeyine göre ifade havuzları.
# {x} yer tutucusu kategoriye özgü bir nesne ile doldurulur.
# ---------------------------------------------------------------------------
COMMON_ASPECTS: dict[str, dict[int, list[str]]] = {
    "personel": {
        5: ["Çalışanlar son derece güler yüzlü ve ilgiliydi", "Personel her sorumuza sabırla cevap verdi",
            "Ekip gerçekten işini seven insanlardan oluşuyor", "Karşılama çok samimiydi, kendimizi evimizde hissettik"],
        4: ["Personel genel olarak ilgiliydi", "Çalışanlar kibar ve yardımseverdi",
            "Ekip yoğunluğa rağmen nazikti"],
        3: ["Personel ne çok ilgili ne de ilgisizdi", "Çalışanlar idare ederdi",
            "Hizmet veren arkadaşlar biraz dalgındı ama kaba değildi"],
        2: ["Personel pek ilgili değildi", "Çalışanlar soru sorduğumuzda isteksiz davrandı",
            "Ekip arasında iletişim eksikliği hemen fark ediliyor"],
        1: ["Personelin tavrı oldukça kabaydı", "Çalışanlar bizi resmen görmezden geldi",
            "Bir çalışan sesini yükselterek konuştu, hiç hoş değildi"],
    },
    "fiyat": {
        5: ["Fiyatlar verilen hizmete göre gayet makul", "Fiyat performans açısından şehrin en iyilerinden",
            "Ödediğimiz paranın fazlasını aldığımızı düşünüyorum"],
        4: ["Fiyatlar uygun sayılır", "Fiyat/performans dengesi fena değil"],
        3: ["Fiyatlar ortalama seviyede", "Ne ucuz ne pahalı, piyasa ne ise o"],
        2: ["Fiyatlar beklentimin üzerindeydi", "Verilen hizmete göre biraz pahalı kaldı"],
        1: ["Fiyatlar fahiş, hesap geldiğinde şaşırdık", "Menüde yazan fiyatla ödediğimiz tutar tutmadı"],
    },
    "temizlik": {
        5: ["Her yer pırıl pırıldı", "Hijyene gösterilen özen hemen göze çarpıyor"],
        4: ["Ortam temiz ve düzenliydi", "Temizlik konusunda bir sorun görmedim"],
        3: ["Temizlik idare eder düzeydeydi", "Bazı köşeler daha özenli olabilirdi"],
        2: ["Temizlik konusunda eksikler vardı", "Masalar ve zemin pek temiz değildi"],
        1: ["Hijyen açısından ciddi sorunlar vardı", "Lavabolar kullanılamayacak durumdaydı"],
    },
    "konum": {
        5: ["Konumu çok merkezi, ulaşımı kolay", "Otopark imkânı olması büyük artı"],
        4: ["Ulaşımı rahat bir yerde", "Konum gayet iyi"],
        3: ["Konum fena değil ama park yeri bulmak zor", "Biraz ara sokakta kalıyor"],
        2: ["Bulmakta zorlandık, tabela yetersiz", "Park sorunu ciddi"],
        1: ["Adres bilgisi yanlış olduğu için yarım saat dolandık"],
    },
    "bekleme": {
        5: ["Hiç bekletmeden ilgilendiler", "Randevu saatine tam uyuldu"],
        4: ["Bekleme süresi makuldü", "Kısa bir beklemeden sonra hemen ilgilenildi"],
        3: ["Biraz bekledik ama yoğunluk göz önüne alınınca anlaşılır", "Bekleme süresi ortalamaydı"],
        2: ["Uzun süre bekletildik", "Söylenen süreden çok daha fazla bekledik"],
        1: ["Bir saatten fazla bekledik ve kimse bilgi vermedi", "Randevumuz olmasına rağmen saatlerce bekletildik"],
    },
}

CATEGORY_ASPECTS: dict[str, dict[str, dict[int, list[str]]]] = {
    "restoran": {
        "lezzet": {
            5: ["{x} gerçekten muhteşemdi", "Yediğimiz {x} uzun zamandır yediğim en iyisiydi",
                "{x} tam kıvamında ve çok lezzetliydi"],
            4: ["{x} lezzetliydi", "{x} beğendik, porsiyon da doyurucuydu"],
            3: ["{x} fena değildi ama sıradandı", "{x} biraz daha baharatlı olabilirdi"],
            2: ["{x} soğuk geldi", "{x} beklediğimiz lezzette değildi"],
            1: ["{x} bayattı, yarısını bıraktık", "{x} resmen yenmeyecek durumdaydı"],
        },
    },
    "kafe": {
        "lezzet": {
            5: ["{x} harikaydı", "{x} şehirde içtiğim en iyisi olabilir"],
            4: ["{x} güzeldi", "{x} gayet başarılıydı"],
            3: ["{x} ortalamaydı", "{x} idare ederdi"],
            2: ["{x} sulandırılmış gibiydi", "{x} ılık geldi"],
            1: ["{x} içilecek gibi değildi", "{x} yanık tadındaydı"],
        },
        "ortam": {
            5: ["Ortam çok huzurlu, çalışmak için ideal", "Müzik seçimi ve dekorasyon çok hoş"],
            4: ["Ortam samimi ve rahat"],
            3: ["Ortam biraz gürültülüydü"],
            2: ["Masalar birbirine çok yakın, rahat değil"],
            1: ["Müzik o kadar yüksekti ki konuşamadık"],
        },
    },
    "otel": {
        "oda": {
            5: ["Odamız geniş, ferah ve çok konforluydu", "Yatak son derece rahattı, deliksiz uyuduk"],
            4: ["Oda temiz ve kullanışlıydı", "Manzara güzeldi, oda yeterliydi"],
            3: ["Oda fotoğraflardakinden biraz küçüktü", "Oda idare ederdi"],
            2: ["Klima düzgün çalışmıyordu", "Odada nem kokusu vardı"],
            1: ["Odada böcek gördük", "Sıcak su gelmedi, değiştirme talebimiz dikkate alınmadı"],
        },
        "kahvalti": {
            5: ["Kahvaltı çeşitliliği çok zengindi", "Açık büfe kahvaltı tek kelimeyle harikaydı"],
            4: ["Kahvaltı yeterliydi"],
            3: ["Kahvaltı sıradandı"],
            2: ["Kahvaltıda ürünler çabuk bitti ve yenilenmedi"],
            1: ["Kahvaltı tam bir hayal kırıklığıydı"],
        },
    },
    "kuafor": {
        "isclik": {
            5: ["{x} tam istediğim gibi oldu", "Usta {x} konusunda gerçekten çok yetenekli"],
            4: ["{x} güzel oldu", "{x} başarılıydı"],
            3: ["{x} fena olmadı ama tam istediğim gibi de değildi"],
            2: ["{x} beklediğimden kötü oldu"],
            1: ["{x} tamamen berbat oldu, başka yerde düzelttirmek zorunda kaldım"],
        },
    },
    "oto_servis": {
        "isclik": {
            5: ["{x} kusursuz yapıldı", "{x} için detaylı bilgi verdiler ve sorun tamamen çözüldü"],
            4: ["{x} düzgün yapıldı"],
            3: ["{x} yapıldı ama biraz uzun sürdü"],
            2: ["{x} sonrası aynı sorun tekrar ortaya çıktı"],
            1: ["{x} yapıldı denildi ama hiçbir şey değişmemişti"],
        },
        "seffaflik": {
            5: ["Değişen parçaları tek tek gösterdiler"],
            4: ["Fiyat önceden net söylendi"],
            3: ["Fatura detayları biraz karışıktı"],
            2: ["Söylenen fiyat ile fatura arasında fark vardı"],
            1: ["Bilgimiz olmadan ek işlem yapıp ücretini istediler"],
        },
    },
    "market": {
        "urun": {
            5: ["Ürün çeşitliliği çok geniş", "Sebze meyve her zaman taze"],
            4: ["Aradığım ürünlerin çoğu vardı"],
            3: ["Çeşit ortalama düzeyde"],
            2: ["Raflar çoğu zaman boş"],
            1: ["Son kullanma tarihi geçmiş ürün satıldı"],
        },
    },
    "klinik": {
        "isclik": {
            5: ["Doktor {x} hakkında çok detaylı bilgi verdi", "{x} süreci son derece profesyonelce yönetildi"],
            4: ["{x} sürecinde gayet ilgilendiler"],
            3: ["{x} hızlıca geçiştirildi gibi hissettim"],
            2: ["{x} hakkında sorularıma tatmin edici cevap alamadım"],
            1: ["{x} konusunda hiçbir açıklama yapılmadı"],
        },
    },
    "spor": {
        "ekipman": {
            5: ["Aletler yeni ve bakımlı", "Ekipman çeşitliliği çok iyi"],
            4: ["Ekipman yeterli"],
            3: ["Bazı aletler eskimiş"],
            2: ["Birçok alet arızalı ve aylardır tamir edilmiyor"],
            1: ["Duşlar çalışmıyor, aletlerin yarısı bozuk"],
        },
    },
}

OBJECTS = {
    "restoran": ["kuzu tandır", "Adana kebap", "mercimek çorbası", "karışık pide", "mantı", "künefe",
                 "ızgara köfte", "hünkâr beğendi", "lahmacun", "ev yemekleri"],
    "kafe": ["filtre kahve", "Türk kahvesi", "latte", "cheesecake", "san sebastian", "demleme çay",
             "limonata", "brownie"],
    "kuafor": ["saç kesimi", "sakal tıraşı", "fön", "boya işlemi", "keratin bakımı"],
    "oto_servis": ["periyodik bakım", "fren balatası değişimi", "yağ değişimi", "arıza tespiti", "lastik değişimi"],
    "klinik": ["muayene", "tedavi", "kontrol", "tahlil sonuçları"],
}

OPENERS: dict[str, dict[str, list[str]]] = {
    "dengeli": {
        "olumlu": ["Geçen hafta ziyaret ettik.", "İlk kez geldim ve memnun kaldım.", "Arkadaş tavsiyesiyle geldik."],
        "notr": ["Geçen hafta ziyaret ettik.", "Birkaç kez geldim, izlenimlerim şöyle."],
        "olumsuz": ["Maalesef beklentimi karşılamadı.", "Uzun süredir gitmek istiyordum ama hayal kırıklığı oldu."],
    },
    "coskulu": {
        "olumlu": ["Bayıldım!", "Kesinlikle favori mekânım oldu!", "Harika bir deneyimdi!"],
        "notr": ["Fena değildi aslında.", "Daha iyisini beklerdim ama yine de güzeldi."],
        "olumsuz": ["Çok üzüldüm açıkçası.", "Hiç beklemiyordum böyle bir şey!"],
    },
    "elestirel": {
        "olumlu": ["Kolay kolay beğenmem ama burası hakkını veriyor.", "Eleştirecek çok az şey buldum."],
        "notr": ["Artıları ve eksileriyle değerlendireyim.", "Objektif olmak gerekirse karışık duygular içindeyim."],
        "olumsuz": ["Açık konuşmak gerekirse çok vasat.", "Bu kadar övülmesini anlamış değilim."],
    },
    "kisa_net": {"olumlu": [""], "notr": [""], "olumsuz": [""]},
    "detayci": {
        "olumlu": ["Cumartesi öğleden sonra dört kişi gittik, detaylı yazmak istedim.",
                   "Deneyimimi madde madde değerlendirmek istiyorum."],
        "notr": ["Hafta içi akşam saatinde gittik, gözlemlerimi paylaşayım."],
        "olumsuz": ["Yaşadıklarımı başkaları da bilsin diye detaylı yazıyorum.",
                    "Pazar günü gittik; süreci baştan sona anlatayım."],
    },
    "aile": {
        "olumlu": ["Çocuklarla birlikte gittik, herkes memnun kaldı.", "Aile olarak keyifli bir gün geçirdik."],
        "notr": ["Ailece gittik, çocuklar için biraz sıkıcıydı."],
        "olumsuz": ["Çocuklarla gitmek için hiç uygun değil.", "Ailemle gittim ve hiçbirimiz memnun kalmadık."],
    },
}

CLOSERS: dict[str, list[str]] = {
    "olumlu": ["Kesinlikle tavsiye ederim.", "Tekrar geleceğim.", "Gönül rahatlığıyla önerebilirim.",
               "Emeği geçen herkese teşekkürler.", "Bölgedeyseniz mutlaka uğrayın."],
    "notr": ["Belki bir şans daha veririm.", "Ortalama bir deneyimdi.", "Beklentiyi çok yüksek tutmamak lazım.",
             "Eksikler giderilirse daha iyi olur."],
    "olumsuz": ["Tavsiye etmiyorum.", "Bir daha gelmeyeceğim.", "Umarım yönetim bu yorumları dikkate alır.",
                "Paranıza ve zamanınıza yazık.", "Daha özenli olmalarını beklerdim."],
}

CONNECTORS = {
    "same": ["Ayrıca", "Bunun yanında", "Üstelik", "Ek olarak", ""],
    "to_neg": ["Ancak", "Ne yazık ki", "Fakat", "Öte yandan"],
    "to_pos": ["Buna karşın", "Yine de", "Öte yandan", "Neyse ki"],
}

EMPHASIS = {"coskulu": ["!", "!!", "."], "kisa_net": ["."], "default": ["."]}


@dataclass
class GeneratedReview:
    rating: int
    sentiment: str
    length: str
    text: str


def pick_rating(sentiment: str, bias: int, rng: random.Random) -> int:
    if sentiment == "olumlu":
        base = rng.choices([4, 5], weights=[4, 6])[0]
    elif sentiment == "olumsuz":
        base = rng.choices([1, 2], weights=[5, 5])[0]
    elif sentiment == "notr":
        base = 3
    else:  # karisik — gerçekçi pozitif çarpık dağılım
        base = rng.choices([1, 2, 3, 4, 5], weights=[10, 8, 14, 28, 40])[0]
    if sentiment == "karisik" and bias:
        base += rng.choice([0, bias])
    return max(1, min(5, base))


def _phrase(pool: dict[int, list[str]], level: int, obj: str, rng: random.Random) -> str:
    lvl = level
    while lvl not in pool:  # en yakın düzeye geri düş
        lvl += 1 if lvl < 3 else -1
    return rng.choice(pool[lvl]).format(x=obj)


def _cap(s: str) -> str:
    return s[:1].upper() + s[1:] if s else s


def generate(
    category: str,
    business_name: str,
    *,
    persona: str = "dengeli",
    sentiment: str = "karisik",
    length: str = "karisik",
    bias: int = 0,
    rating: int | None = None,
    rng: random.Random | None = None,
) -> GeneratedReview:
    rng = rng or random.Random()
    persona = persona if persona in PERSONAS else "dengeli"
    if rating is None:
        rating = pick_rating(sentiment, bias, rng)
    sent = SENTIMENT_OF[rating]
    if length not in LENGTHS:
        length = rng.choices(["kisa", "orta", "uzun"], weights=[3, 5, 2])[0]
    if persona == "kisa_net" and length == "uzun":
        length = "orta"
    lo, hi = LENGTHS[length]
    n_body = rng.randint(lo, hi)

    aspects = dict(COMMON_ASPECTS)
    aspects.update(CATEGORY_ASPECTS.get(category, {}))
    objs = OBJECTS.get(category, ["hizmet"])
    # Kategoriye özgü konuları öne al ki yorum alakalı olsun.
    specific = list(CATEGORY_ASPECTS.get(category, {}).keys())
    common = list(COMMON_ASPECTS.keys())
    rng.shuffle(specific)
    rng.shuffle(common)
    order = specific + common
    chosen = order[: min(n_body, len(order))]

    sentences: list[str] = []
    opener = rng.choice(OPENERS[persona][sent])
    if opener and length != "kisa":
        sentences.append(opener)

    prev_level = None
    used_conn: set[str] = set()
    for i, asp in enumerate(chosen):
        # Konu başına puan sapması: 3 yıldızlı yorumda artı ve eksi karışır.
        jitter = rng.choice([-1, 0, 0, 1]) if rating == 3 else rng.choice([0, 0, 0, -1 if rating >= 4 else 1])
        level = max(1, min(5, rating + jitter))
        text = _phrase(aspects[asp], level, rng.choice(objs), rng)
        if i > 0 and prev_level is not None:
            if prev_level >= 4 and level <= 3:
                kind = "to_neg"
            elif prev_level <= 3 and level >= 4:
                kind = "to_pos"
            else:
                kind = "same"
            options = [c for c in CONNECTORS[kind] if c not in used_conn] or [""]
            conn = rng.choice(options) if kind != "same" or rng.random() < 0.5 else ""
            if conn:
                used_conn.add(conn)
                text = f"{conn} {text[:1].lower()}{text[1:]}"
        prev_level = level
        end = rng.choice(EMPHASIS.get(persona, EMPHASIS["default"])) if sent == "olumlu" else "."
        sentences.append(_cap(text) + end)

    if length != "kisa" or rng.random() < 0.5:
        sentences.append(rng.choice(CLOSERS[sent]))
    if persona == "detayci" and length == "uzun":
        sentences.append(f"Genel puanım {rating}/5.")

    return GeneratedReview(rating=rating, sentiment=sent, length=length, text=" ".join(s for s in sentences if s))
