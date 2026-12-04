# Skridttæller (Android)

Første version af en skridttæller-app til Android, skrevet i Kotlin uden eksterne biblioteker.

## Hvad den kan
- Tæller skridt i baggrunden med telefonens indbyggede skridtsensor (`TYPE_STEP_COUNTER`), også når appen er lukket og efter genstart.
- Viser dagens skridt og km i appen, i en fast notifikation og i en widget på hjemmeskærmen.
- Gemmer historik for tidligere døgn (op til 365 dage) og viser dem i appen.
- Døgnet skifter ved midnat efter telefonens tidszone.

## Antagelser (sig til, hvis noget skal være anderledes)
- **Km er et skøn:** skridt × skridtlængde. Standard er 75 cm, og den kan ændres i appen. Ingen GPS.
- Kræver Android 8.0 (API 26) eller nyere og en telefon med skridtsensor (det har næsten alle nyere telefoner).
- Android kræver en fast notifikation ("Tæller skridt") for at tælle i baggrunden. Den viser samtidig dagens tal.
- Skridt tilskrives det døgn, hvor telefonen melder dem. Skridt taget før appen blev installeret tælles ikke.
- Appen bruger kun en lille widget (2×1) med skridt og km.

## Byg og installer
1. Installer [Android Studio](https://developer.android.com/studio) (det medbringer Android SDK og Java).
2. Pak zip-filen ud og vælg **File › Open** på mappen `skridttaeller`.
3. Vent til Gradle-synkroniseringen er færdig.
4. Slå udviklertilstand og USB-fejlfinding til på telefonen, tilslut den, og tryk **Run ▶**.
   Eller byg en APK med **Build › Build App Bundle(s) / APK(s) › Build APK(s)** og kopiér den til telefonen.

Fra kommandolinjen (med Android SDK installeret og `ANDROID_HOME` sat):
```
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Første start
- Giv tilladelse til **Fysisk aktivitet** og **Notifikationer**, når appen spørger.
- Tilføj widgetten: tryk længe på hjemmeskærmen › Widgets › Skridttæller.
- Nogle telefoner (fx Xiaomi, Huawei, Samsung) lukker baggrundsapps aggressivt. Sæt i så fald batteriindstillingen for Skridttæller til "Ubegrænset".

## Filer
- `StepCounterService.kt`: baggrundstjenesten der lytter på sensoren.
- `StepRepository.kt`: gemmer skridt pr. døgn og regner km.
- `StepWidgetProvider.kt`: widgetten.
- `MainActivity.kt`: skærmen med i dag, historik og skridtlængde.
- `BootReceiver.kt`: starter tællingen igen efter genstart.
