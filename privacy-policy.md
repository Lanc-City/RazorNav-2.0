# Privacy Policy — RazorNav 2.0

**Effective Date:** December 16, 2026  
**App Name:** RazorNav 2.0  
**Package Name:** `com.aistudio.razornav.rn2xkp`

RazorNav 2.0 ("we," "our," or "the app") is a vehicle navigation application for Android phones and Android Auto. This policy explains what information the app accesses, how external routing and search requests work, and how settings and saved places are stored.

## 1. Live Location Data
- **Foreground & Active Navigation Location:** RazorNav 2.0 uses device location services (such as `FusedLocationProviderClient`) to display your live position, speed, heading, and nearby search bias on the map, compute turn-by-turn routes, and project synchronized navigation views to Android Auto.
- **Background & Foreground Service Location:** When active navigation or location tracking runs while the screen is off or on an Android Auto display, the app may use a location foreground service and, where granted, background location access solely to keep live navigation guidance and route tracking active.
- **No First-Party Location Tracking Servers:** RazorNav 2.0 does not operate its own backend database to log, sell, or build advertising profiles from your location history.

## 2. Destination Search (Photon) & Route Calculation (Valhalla)
- **Address & Place Search:** When you search for a destination, the app sends your search query and current approximate or live coordinates (used for location biasing) to the public **Photon** geocoding service (`https://photon.komoot.io/api/`).
- **Turn-by-Turn Routing:** When you preview or start a route, the app sends origin, destination, and routing parameters (such as vehicle costing, alternates, and units) to the public **Valhalla** routing service (`https://valhalla1.openstreetmap.de/route`).
- **Network Requests:** Standard HTTP/HTTPS network requests to these external services necessarily transmit the request parameters and your device's network connection metadata (such as IP address) to the server hosting that endpoint. Those third-party services operate under their own server logs and policies.

## 3. Local Storage (`SharedPreferences`) & Map Assets
- **On-Device Preferences & Saved Places:** RazorNav 2.0 stores your preferences and places locally on your device using Android `SharedPreferences`, including:
  - Map theme mode (**Auto** or **Manual** selection of **Day**, **Dusk**, or **Night**) and HUD display preferences.
  - Turn-by-turn voice guidance mode (**Normal**, **Less chatty**, **Only alerts**, or **Off**).
  - Saved **Home**, **Work**, and **Recent** destinations.
- **Bundled Map Styles:** Map style definitions (`razornav_day.json`, `razornav_dusk.json`, and `razornav_night.json`) are bundled locally within the app's assets.

## 4. Data Sharing & Retention
- **No Sale of Personal Data:** We do not sell or rent your location or search data to data brokers or advertisers.
- **Local Retention:** Data stored in `SharedPreferences` remains on your device until you change or clear it within the app, clear app storage in Android settings, or uninstall the app.

## 5. Your Controls & Choices
- **Location Permissions:** You can grant, restrict, or revoke location permissions at any time in your Android device settings. Disabling location access prevents live GPS positioning, location-biased search, and turn-by-turn navigation.
- **Clearing Saved Data:** You can remove saved places or reset preferences in the app or clear all locally stored app data via **Android Settings → Apps → RazorNav 2.0 → Storage & cache → Clear storage**.

## 6. Contact
If you have questions about this privacy policy or RazorNav 2.0, contact the developer at:  
**Email:** support@razornav.example
