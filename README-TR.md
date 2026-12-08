<div align="center">
  <img src="art/icon.png" alt="Brief" width="120">

  # Brief

  **Hava durumu, sıradaki etkinlik ve sıradaki alarmı gösteren saat widget'ı**

  [![Son Sürüm](https://img.shields.io/github/v/release/aykq/brief?label=indir&color=blue)](https://github.com/aykq/brief/releases/latest)
  [![Lisans: MIT](https://img.shields.io/badge/lisans-MIT-green)](LICENSE)
  [![Platform](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/aykq/brief/releases)

  [English](README.md)
</div>

---

Brief; saati, tarihi, hava durumunu, takvimindeki sıradaki etkinliği ve sıradaki alarmı ortalanmış tek bir blokta gösteren bir Android ana ekran widget'ıdır.

## Özellikler

- **Saat ve tarih**: telefonunun 12/24 saat ayarını izler.
- **Hava durumu**: [Breezy Weather](https://github.com/breezy-weather/breezy-weather) uygulamasındaki ilk konumun ya da senin seçtiğin şehir için [Open-Meteo](https://open-meteo.com/) verisinin ikonu ve sıcaklığı. 3 saatten eski veri soluk gösterilir.
- **Sıradaki etkinlik**: 14 gün ileriye bakar. Süren ya da bir saat içinde başlayacak saatli etkinlik önce gelir, sonra bugünün tüm gün etkinlikleri, sonra en yakın etkinlik. `+2`, o gün iki tüm gün etkinlik daha olduğunu gösterir.
- **Sıradaki alarm**: sıradaki alarmının ne zaman çalacağını gösterir.
- **Dokunma**: saat alarmlarını, tarih takvimini, etkinlik ayrıntısını, hava durumu ise seçtiğin uygulamayı açar.
- **Sıcaklık birimi**: otomatik, Celsius ya da Fahrenheit.

## Kurulum

**[GitHub Releases](https://github.com/aykq/brief/releases/latest)** sayfasından `brief-*.apk` dosyasını indirip telefonunda aç.

**Gereksinim:** Android 8.0 ya da üstü.

## Başlarken

1. Brief'i aç. Etkinlik satırını istiyorsan takvime erişim izni ver.
2. Hava durumu için Breezy Weather erişimine izin ver ya da bir şehir seç.
3. Brief widget'ını ana ekrana ekle (en iyi 5x2 durur).
4. İsteğe bağlı, havanın anında güncellenmesi için: Breezy Weather ayarlarında "External modules" altından konum güncelleme bildirimi verisini Brief'e gönder.

## Gizlilik

Takvim ve alarm bilgilerin telefondan çıkmaz. Brief internete yalnız Open-Meteo için bağlanır: aradığın şehir adı ve hava durumunu almak için o şehrin koordinatları gönderilir. Reklam, analiz aracı ve hesap yok.

## Bilinen Sınırlar

- Uygulama yalnız İngilizce.
- Breezy Weather kullanılırken yalnız ilk konum gösterilir.
- Tüm takvimlerin dahildir; takvim seçimi yok.
- Android uygulamalara yalnız en yakın tek alarmı bildirir. O alarmı bir saat, alarm ya da uyku uygulaması kurmadıysa (örneğin takvim hatırlatıcısıysa) alarm satırı gizlenir.
- Yalnız bir Samsung telefonda denendi.

## Derleme

JDK 17 ve Android SDK gerekir.

```
./gradlew assembleDebug
```

`BRIEF_RELEASE_KEYSTORE` ve `BRIEF_RELEASE_KEYSTORE_PASSWORD` tanımlıysa release derlemesi imzalanır.

## Lisans

[MIT](LICENSE). Hava ikonları hariç: Breezy Weather'dan alınıp yeniden boyutlandırıldı ve ek koşullu LGPL-3.0 ile lisanslıdır, bkz. [licenses/Breezy-Weather-icons.txt](licenses/Breezy-Weather-icons.txt). Hava verisi: [Open-Meteo.com](https://open-meteo.com/), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
