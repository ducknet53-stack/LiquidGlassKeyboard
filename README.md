# Liquid Glass Keyboard

iOS Liquid Glass tasarımından ilham alan, gerçek bir Android sistem klavyesi.
Native Android, Kotlin, `InputMethodService`.

## Özellikler

- Türkçe Q ve İngilizce Q klavye düzeni (klavyedeki TR/EN tuşuyla veya uygulamadan değiştirilir)
- Shift: tek dokunuş büyük harf, çift dokunuş Caps Lock
- Silme (uzun basınca kelime silme), boşluk, Enter
- Sayı ve sembol ekranı (`?123` / `ABC`)
- Emoji paneli (48 emoji, dokununca metne eklenir)
- Pano paneli: üstteki pano simgesine dokununca son kopyalanan metinler listelenir, dokununca yapıştırılır, Temizle ile silinir. Pano yalnızca tuşa dokununca okunur.
- Koyu / açık / sistem teması — klavyedeki 🌙/☀️ tuşuyla da değişir
- Klavye yüksekliği ayarı (200–360dp)
- Titreşim açma/kapatma
- Yarı saydam buzlu cam tuşlar, yumuşak yansıma, yuvarlatılmış köşeler, tuş basma animasyonu
- Açık tema örnek görünümündedir: bembeyaz tuşlar, açık pembe-beyaz cam zemin, lavanta Shift/Enter tuşları; üstte şeffaf simgeli araç çubuğu (dil, emoji, pano, ayarlar, tema)
- Boşluk tuşu o anki dili gösterir ("Türkçe" / "English"); 🌐 tuşu sistem klavye seçicisini açar

## Kurulum (telefonda)

1. Uygulamayı açın.
2. **1. Klavyeyi Etkinleştir** — listede *Liquid Glass Keyboard*'u açın.
3. **2. Varsayılan Klavye Olarak Seç** — klavye seçiciden *Liquid Glass Keyboard*'u seçin.
4. Herhangi bir metin alanına dokunun.

## APK derleme (GitHub Actions)

Her `main` push'unda Actions otomatik olarak debug APK derler.
Actions sekmesi → son çalışma → **Artifacts** → `liquid-glass-keyboard-debug` →
`app-debug.apk` dosyasını indirip telefona kurun.

Yerelde: `./gradlew assembleDebug`

## Proje mimarisi

```
app/src/main/
  AndroidManifest.xml            # MainActivity + BIND_INPUT_METHOD servisi
  res/xml/method.xml             # IME tanımı, tr_TR ve en_US subtype
  res/layout/activity_main.xml   # Kurulum + ayar ekranı
  res/layout/keyboard_view.xml   # Klavye kökü + emoji paneli
  res/drawable/glass_*.xml       # Liquid Glass tuş görünümleri
  res/values/colors.xml          # Açık tema renkleri
  res/values-night/colors.xml    # Koyu tema renkleri
  java/com/ducknet53/liquidglasskeyboard/
    LiquidGlassKeyboardService.kt  # InputMethodService, InputConnection ile yazma
    KeyboardLayouts.kt             # TR / EN / sembol / emoji tanımları
    KeyboardPreferences.kt         # Dil, tema, yükseklik, titreşim
    MainActivity.kt                # Etkinleştir / seç / ayarlar
```

- `compileSdk 34`, `minSdk 24`, `targetSdk 34`
- Paket: `com.ducknet53.liquidglasskeyboard`
