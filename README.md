# Tarla Hesabı

Çiftçiler için tarla muhasebesi: dönüm başı maliyet, kâr/zarar ve ortaklar arası adil hesaplaşma.
Android · Kotlin · Jetpack Compose · Navigation 3 · Room. İnternet gerekmez; veriler telefonda tutulur.

## Ne yapar?

- **Tarla / sezon:** Her tarla için ürün dönemi (ör. "Dere – Buğday 2026") açılır, ekilen dönüm girilir.
- **Masraf:** Gübre, tohum, ilaç, mazot, sulama, işçilik, makine, kira, nakliye… Miktar × fiyat ya da
  doğrudan tutar girilebilir; **"dönüm başına gir"** seçilirse sezonun dönümüyle çarpılır.
- **Masrafın kaynağı:**
  - *Cepten* – kişi parayı ödedi.
  - *Stoktan* – kişinin kendi deposundaki malzeme kullanıldı. Fiyat her seferinde seçilir:
    alış fiyatı (ağırlıklı ortalama) ya da o günkü piyasa fiyatı. Seçilen fiyat kayda sabitlenir.
  - *Emek / makine* – kişi kendi traktörü veya emeğiyle iş yaptı; işin değeri katkı sayılır.
- **Stok / depo:** Malzeme ve sahibi, stok girişleri. Eldeki miktar = girişler − sezonlardaki kullanımlar
  (masraf silinince stok kendiliğinden düzelir). Stok alımı masraf sayılmaz; kullanıldığında masraf olur.
- **Gelir:** Ürün satışı vb.; parayı kimin teslim aldığı kaydedilir. Verim (kg/dönüm) gösterilir.
- **Ortaklık:** Masraf ve gelir payları ayrı oranlanabilir (ör. toprak sahibi masrafa %0, gelire %30).
- **Hesaplaşma:** Herkesin katkısı, payı, kâr/zarar payı ve bakiyesi; "kim kime ne kadar ödemeli"
  en az sayıda ödemeyle gösterilir. "Ödendi" ile ödeme kaydedilince hesap kapanır.
- **Paylaşım:** Sezon özeti WhatsApp/SMS'e düz metin olarak gönderilir.

## Hesap kuralı

Her kişi için: `bakiye = katkı − masraf payı + gelir payı − eline geçen gelir + verdiği ödemeler − aldığı ödemeler`.
Pozitif bakiye alacak, negatif borçtur. Tutarlar kuruş (Long), oranlar baz puan (10000 = %100) olarak
tutulur; artan kuruşlar belirli bir kurala göre dağıtıldığı için bakiyelerin toplamı her zaman tam sıfırdır.

## Proje yapısı

```
app/src/main/java/com/tarlahesap/app/
  domain/   SeasonCalculator (hesap motoru), StockMath, Money (TR sayı/para biçimi), SeasonReport
  data/     Room varlıkları, DAO'lar, TarimRepository (tek veri kapısı)
  ui/       AppNav (Navigation 3 rotaları), season/, stock/, fields/, people/, common/, theme/
app/schemas/  Room şema dosyaları (migration için saklanır)
design/       Uygulama ikonu kaynağı
```

## Derleme ve test

```
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # hesap motoru + uçtan uca (Robolectric) ekran testi
```

Gereksinimler: JDK 17, Android SDK (compileSdk 37, build-tools 36). AGP 9.2 / Gradle 9.4.1 / Kotlin 2.4.

## Buluta geçiş için hazırlık

Tüm kayıtlarda UUID kimlik, `updatedAt` ve `deleted` (silme işareti) alanları var; kayıtlar fiziksel olarak
silinmez. Ekranlar yalnızca `TarimRepository` arayüzünü kullanır; senkronizasyon bu arayüzün arkasına
eklenebilir. Şema değişikliklerinde Room `Migration` yazılmalı (yıkıcı migration kullanılmıyor).
