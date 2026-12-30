# Satır Arası

İnsanların davranışlarını ve mesajlarını Claude ile analiz edip nasıl hareket edeceğini ve ne yazacağını öneren Android uygulaması (Android 8.0 ve üzeri).

- Her kişinin konuşması ayrı tutulur; yeni analizler önceki konuşmayı dikkate alır.
- Cevaplar dört başlıkta gelir: Davranış analizi, Asıl mesele, Yapman gereken, Vereceğin cevap.
- Hazır cevaplar tek dokunuşla kopyalanır; daha sakin, mesafeli, kararlı, diplomatik ya da sert hali istenebilir.

## Kullanım

Uygulama, kullanıcının kendi Claude API anahtarıyla çalışır (<https://platform.claude.com/settings/keys>). Anahtar Android Keystore ile şifrelenir, konuşmalar telefonda saklanır. Gönderilen mesajlar o kişinin önceki konuşmasıyla birlikte Anthropic'e iletilir. Anahtar yoksa mesaj, talimatlarla birlikte başka bir uygulamaya paylaşılabilir.

## Derleme

JDK 17+ ve Android SDK 36 gerekir.

    ./gradlew testReleaseUnitTest assembleRelease

APK: `app/build/outputs/apk/release/`. İmza anahtarı depoda değildir; kök dizine `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) konmazsa derleme makinesinin debug anahtarı kullanılır. Kurulu uygulamanın güncellenebilmesi için aynı anahtar gerekir.

## Yapı

- `app/src/main/assets/index.html`: arayüz, talimat metni (`SYSTEM`) ve istek gövdesi
- `ApiClient.java`: Messages API'ye akışlı istek
- `SecretStore.java`: API anahtarının şifreli saklanması
- `MainActivity.java`: WebView ve arayüzle köprü
