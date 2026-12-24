# Ciferník 24 — Ciferník pro Samsung Galaxy Watch (Wear OS 5 / 6)

🌐 **Webová prezentace & stažení:** https://cifernik.zkusmo.cz (GitHub Pages)

Vlastní minimalistický digitální ciferník ve formátu **Watch Face Format v2 (WFF v2)** s živým **24hodinovým grafem počasí**, českým datem, tepem, kroky, baterií a východem/západem Slunce. Testováno přímo na **Samsung Galaxy Watch6 Classic** a kompatibilní s **Galaxy Watch8**.

## Struktura projektu

- **`watchface/`** (`cz.stanislav.cifernik`) — čistě deklarativní WFF v2 ciferník (`android:hasCode="false"`), plně přizpůsobitelný přímo v aplikaci **Galaxy Wearable** (*Styl* + *Komplikace*):
  - **5 sjednocených barevných motivů:** Zelená, Malinová, Modrá, Zlatá, Čistě bílá (monochrom). Zvolená barva automaticky přebarví všechny 4 okrajové panely, tep, den v týdnu, rok, sekundy i celý 24h graf počasí; hlavní datum (`22. 12.`) a čas (`23:50`) zůstávají čistě bílé.
  - **Formát data:** `úterý 22. 12. 2026`, `út 22. 12. 2026`, nebo `úterý 22. 12.` (den a měsíc zvětšené tučně, den týdne a rok srovnané na střed výšky).
  - **24h digitální čas + 50% sekundy** s vycentrovanými dvojtečkami (sekundy lze ve *Stylu* vypnout).
  - **6 přizpůsobitelných slotů komplikací:**
    1. Horní levý okraj — Kroky (ikona, počet, plynulý oblouk).
    2. Horní pravý okraj — Baterie (11 dílků rostoucích vzhůru, procenta, ikona).
    3. Horní střed — Tep srdce (vycentrovaný s volným místem na 12. hodině pro systémové ikony Samsungu, např. Nerušit).
    4. Spodní levý okraj — Počasí dnes, pocitová teplota a zítřek.
    5. Spodní pravý okraj — Východ a západ Slunce (`☼↑HH:MM ↓HH:MM`).
    6. Spodní střed — 24h graf teploty (`°C`) a srážek (déšť/sníh) se srozumitelným českým souhrnem.
  - **Centrovaný Always-On Display (AOD).**
- **`weather-provider/`** (`cz.stanislav.pocasigraf`) — lehká doprovodná Wear OS aplikace poskytující 3 komplikace:
  - `WeatherGraphComplicationService` — 24h předpověď z [Open-Meteo](https://open-meteo.com/) (zdarma, bez API klíče; GPS s výchozí zálohou Tábor), vykreslená jako čistý bílý alfa-kanálový bitmap, který ciferník automaticky přebarvuje podle aktivního motivu.
  - `RimWeatherComplicationService` — stručný přehled počasí pro spodní levý okraj.
  - `AstroComplicationService` — offline astronomický výpočet východu a západu Slunce (Meeusovy rovnice).
  - `MainActivity` — minimalistické nastavení polohy (GPS / české město) a tlačítko pro okamžité obnovení dat přímo na hodinkách.
- **`hotove-apk/`** — připravené podepsané instalační balíčky (`1-pocasi-graf.apk`, `2-cifernik-24.apk`) a instalační skript `nahrat-do-hodinek.ps1`.

## Instalace do hodinek (přes Wi-Fi ADB)

1. Na hodinkách zapněte *Nastavení → O hodinkách → Informace o softwaru → 7× klepněte na Verzi softwaru*.
2. V *Možnosti pro vývojáře* zapněte **Ladění ADB** a **Bezdrátové ladění** (hodinky i PC na stejné Wi-Fi).
3. Spusťte `hotove-apk/nahrat-do-hodinek.ps1` (nebo ručně přes `adb pair` + `adb connect`):
   ```powershell
   adb install -r hotove-apk/1-pocasi-graf.apk
   adb install -r hotove-apk/2-cifernik-24.apk
   ```
4. Po instalaci na hodinkách zase vypněte *Bezdrátové ladění / Ladění ADB*.

## Sestavení ze zdrojového kódu

Vyžaduje JDK 17 a Android SDK 35 (`local.properties` s cestou `sdk.dir=...`):

```powershell
# Validace WFF v2 schématu
java -jar wff-validator.jar 2 watchface/src/main/res/raw/watchface.xml

# Sestavení obou modulů
gradle :weather-provider:assembleRelease :watchface:assembleRelease
```

Poznámka: Z `watchface-release.apk` je potřeba před finálním `zipalign` a `apksigner sign` odstranit prázdný `classes.dex`, protože WFF v2 ciferník deklaruje `android:hasCode="false"`.

## Licence

- Vlastní části projektu jsou zveřejněny pod licencí [CC BY-NC-ND 4.0](https://creativecommons.org/licenses/by-nc-nd/4.0/deed.cs) (viz [`LICENSE`](LICENSE)).
- Zkompilované knihovny AndroidX a Kotlin v `hotove-apk/1-pocasi-graf.apk` se řídí licencí Apache 2.0 (viz [`LICENSES/Apache-2.0.txt`](LICENSES/Apache-2.0.txt)).
- Data počasí poskytuje [Open-Meteo](https://open-meteo.com/) pod licencí CC BY 4.0 (nekomerční použití).
- Neoficiální projekt — není spojen se společnostmi Samsung ani Google.
