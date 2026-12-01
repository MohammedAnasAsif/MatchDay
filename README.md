# Matchday Tracker

A free football app to follow fixtures, check live scores and create lineups with an interactive tactics board. It comes as an **Android app** and a **website**, with no ads, no accounts and no payments. Everything runs on free tiers.

| Feature | Website | Android |
|---|---|---|
| Fixtures and results by day, in your local time | ✓ | ✓ |
| Live scores that refresh automatically | ✓ | ✓ |
| Match pages: goals, cards, substitutions, lineups | ✓ | ✓ |
| League tables | ✓ | ✓ |
| Tactics board: 7 formations, drag players, rename, draw arrows, opponent team, undo | ✓ | ✓ |
| Save lineups (on the device), share as a link, export as an image | ✓ | ✓ |
| Open a real team's lineup on the tactics board from its match page | ✓ | ✓ |

Share links work both ways. A lineup shared from the app opens on the website, and the app offers to open links from the website.

## How it fits together

```
 Android app ─┐
              ├──►  API (Cloudflare Worker, free)  ──►  football-data.org (free tier)
 Website ─────┘     caches responses, hides the API key,
 (Cloudflare Pages, free)   serves sample data when there's no key
```

```
shared/    Formations and the lineup/API contracts used by both clients (see shared/README.md)
worker/    The API: TypeScript Cloudflare Worker
web/       The website: Next.js, exported as a static site
android/   The Android app: Kotlin + Jetpack Compose
```

**Without an API key the API serves realistic sample data.** It includes matches that are always in play, so you can try everything straight away. Add a key and it switches to real data automatically.

## About the free data

[football-data.org](https://www.football-data.org)'s free tier covers 12 competitions: Premier League, La Liga, Serie A, Bundesliga, Ligue 1, Champions League, Eredivisie, Primeira Liga, Championship, Brasileirão, the Euros and the World Cup. Its limits are:

- **Live scores are delayed** a few minutes on the free tier.
- **10 requests per minute.** The API caches responses and shares them between all users, so this covers many users. While a match is live it refreshes every 30 seconds, and less often otherwise. If the limit is hit, it serves the last good copy instead of failing.
- Detailed events (scorers, cards) and lineups depend on what the free tier provides for each competition. The app hides sections that have no data.

## Run it on your computer

You need Node.js 20+ (and JDK 17 + Android Studio for the app).

```bash
# 1. API: http://localhost:8787 (sample data)
cd worker && npm install && npm run dev:node
#    for real data:  FOOTBALL_DATA_TOKEN=your-key npm run dev:node
#    or with Cloudflare's local runtime:  npx wrangler dev

# 2. Website: http://localhost:3000
cd web && npm install && npm run dev
```

**Android:** open the `android/` folder in Android Studio and press Run. On the emulator the app reaches your local API at `10.0.2.2:8787` automatically. To build from the command line, run `cd android && ./gradlew assembleDebug`.

Tests: `cd worker && npm test` (API) and `cd android && ./gradlew testDebugUnitTest` (lineup format, including links made by the website).

## Put it online for free

### 1. Get a football-data.org key

Register at <https://www.football-data.org/client/register>. The key is emailed to you.

### 2. Deploy the API (Cloudflare Workers, free plan)

```bash
cd worker
npx wrangler login
npx wrangler secret put FOOTBALL_DATA_TOKEN   # paste your key
npx wrangler deploy
```

Wrangler prints the API address, for example `https://matchday-tracker-api.<you>.workers.dev`. Check it with `/api/health`, which should say `"mode":"live"`.

### 3. Deploy the website (Cloudflare Pages, free plan)

```bash
cd web
NEXT_PUBLIC_API_BASE=https://matchday-tracker-api.<you>.workers.dev npm run build
npx wrangler pages project create matchday-tracker   # first time only
npx wrangler pages deploy out --project-name matchday-tracker
```

The `out/` folder is a plain static site, so GitHub Pages, Netlify or any static host works too.

### 4. Build the Android app for your API

```bash
cd android
./gradlew assembleRelease \
  -Pmatchday.apiBaseUrl=https://matchday-tracker-api.<you>.workers.dev \
  -Pmatchday.webBaseUrl=https://matchday-tracker.pages.dev
```

The APK is written to `android/app/build/outputs/apk/release/app-release.apk`. You can also set these two values in `android/gradle.properties`.

## GitHub automation

| Workflow | When | What |
|---|---|---|
| `ci.yml` | every push / PR | Tests the API, builds the website and the APK (downloadable from the run's **Artifacts**) |
| `release.yml` | push a tag like `v1.0.0` | Creates a GitHub Release with the APK attached, so people can download it for free |
| `deploy.yml` | push to `main` | Deploys the API and website to Cloudflare (off until you enable it) |

Set these in **Settings → Secrets and variables → Actions**:

- **Variables:** `API_BASE_URL` (your Worker address) and `WEB_BASE_URL` (your website address). They're built into the app and website.
- **To enable deploys:** add the variable `DEPLOY_CLOUDFLARE` = `true`, plus the secrets `CLOUDFLARE_API_TOKEN` (a token using the "Edit Cloudflare Workers" template) and `CLOUDFLARE_ACCOUNT_ID`. Set the football-data key once with `wrangler secret put` as above.
- **Optional, for a stable app signature:** without these, release APKs are signed with a debug key. That's fine for testing, but users would have to uninstall before installing an update signed with a different key. Create a key once:

  ```bash
  keytool -genkeypair -v -keystore release.jks -alias matchday -keyalg RSA -keysize 2048 -validity 10000
  base64 -w0 release.jks   # → secret MATCHDAY_KEYSTORE_BASE64
  ```

  Then add the secrets `MATCHDAY_KEYSTORE_PASSWORD`, `MATCHDAY_KEY_ALIAS` (`matchday`) and `MATCHDAY_KEY_PASSWORD`. Keep `release.jks` safe and never commit it.

Publishing on Google Play is optional. It needs a Google Play developer account, which has a one-time registration fee. GitHub Releases is free.

## Tech notes

- **API:** about 900 lines of TypeScript with no runtime dependencies. Caching uses two levels, in memory and Cloudflare's edge cache, with stale-on-error fallback, plus a per-instance request budget under the provider's limit. Matches are requested per UTC day and filtered to the user's local day, so users in every time zone share the same cached data.
- **Website:** Next.js static export, no UI framework, hand-written CSS. The tactics board is SVG with pointer events, so mouse and touch both work.
- **Android:** Jetpack Compose with Material 3, OkHttp and kotlinx.serialization, and Coil for SVG crests. The board is drawn on a Compose `Canvas`, and the same drawing code renders the shareable image. Polling stops while the app is in the background.
- **Versions:** the Android build uses AGP 8.7, Kotlin 2.1 and Compose BOM 2024.12, a well-tested combination. Moving to AGP 9 / newer Compose later is a self-contained upgrade.
