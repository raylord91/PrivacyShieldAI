# Manuale Tecnico — PrivacyShield AI

## 1. Architettura & Principi Local-First
- **Package**: `it.privacyshield`
- **Build**: Gradle Kotlin DSL, AGP 9.1.1, Kotlin 2.4+, KSP, `minSdk = 28`, `targetSdk = 35`.
- **Zero Cloud Egress**: `AndroidManifest.xml` non dichiara `android.permission.INTERNET` né `android:allowBackup`. Tutte le dipendenze di rete (Retrofit, OkHttp, Firebase) sono escluse dal grafo di build.

## 2. Sicurezza, Crittografia & Persistenza
- **PIN & Keystore**: Il PIN a 6 cifre è sottoposto a derivazione `PBKDF2WithHmacSHA256` (120.000 iterazioni, salt casuale da 16 byte via `SecureRandom`) e salvato in `EncryptedSharedPreferences` (`MasterKey.KeyScheme.AES256_GCM`). La verifica utilizza confronto a tempo costante (`MessageDigest.isEqual`).
- **Database Cifrato (Room + SQLCipher 4.x)**: La passphrase casuale a 256 bit del database SQLCipher è generata localmente e cifrata mediante chiave simmetrica residente in `AndroidKeyStore` (`KeyProperties.PURPOSE_ENCRYPT or PURPOSE_DECRYPT`, `AES/GCM/NoPadding`).
- **Sessioni Effimere (`EphemeralMemoryStore`)**: Gestite esclusivamente in `StateFlow` in RAM volatile; escluse da Room/SQLCipher e da Audit Log, con pulizia automatica a scadenza TTL e zeroing su distruzione manuale o chiusura.
- **Backup `.enc`**: Formato binario autenticato `PSBACKUPv1` cifrato con `AES/GCM/NoPadding` (IV 12 byte) e chiave derivata da passphrase utente tramite `PBKDF2WithHmacSHA256` (150.000 iterazioni, salt 16 byte).

## 3. Motore Ibrido di Rilevamento & Coreference
- **Livello 1 (Deterministico)**:
  - Codice Fiscale italiano con tabella pesi pari/dispari e controllo 16° carattere.
  - Partita IVA italiana a 11 cifre con algoritmo Luhn / mod-10.
  - IBAN IT/SEPA con validazione ISO 7064 mod-97-10.
  - Regex validate per Email, Telefoni IT/Intl, IPv4 (ottetti `0..255`), Token/JWT/Bearer/API Key, Date (numeriche e mesi italiani testuali con parsing `LocalDate`) e Importi monetari.
- **Livello 2 (SLM Locale + NER Italiano)**:
  - `LocalSlmEngine` verifica la presenza di `files/models/gemma-2b-it-gpu-int4.bin` (o modelli `.bin`/`.task`) e inizializza `LlmInference` di MediaPipe Tasks GenAI in locale.
  - `ItalianHeuristicNerEngine` applica dizionari lessicali italiani, onorifici (`Sig.`, `Dott.`, `Avv.`, `Ing.`, ecc.), suffissi societari (`S.r.l.`, `S.p.A.`, enti pubblici), toponimi stradali e ruoli aziendali/pubblici.
- **Coreference & Priorità Sovrapposizioni**:
  - Decomposizione coerente di nomi completi (`Mario Rossi` -> `[NOME_1] [COGNOME_1]`, con risoluzione successiva di `sig. Rossi` -> `sig. [COGNOME_1]` e `Mario` -> `[NOME_1]`).
  - Risoluzione sovrapposizioni per priorità: `MANUAL > BLACKLIST > DETERMINISTIC > SLM_NER`, quindi lunghezza dello span.
- **Parser Re-idratazione Tollerante**:
  - Riconosce varianti alterate dagli LLM (`[TAG]`, `TAG`, `tag`, `**TAG**`, `{TAG}`, `<TAG>`, `[[TAG]]`) e ripristina anche le date soggette a Date Shifting.

## 4. Moduli Nativi Android
- **Documenti `.docx` e `.pdf`**: Parsing ed esportazione OOXML nativa via `ZipInputStream`/`ZipOutputStream` + DOM XML (preservando paragrafi, `<w:b/>`, `<w:i/>` e tabelle `<w:tbl>`); estrazione PDF via `pdfbox-android` con fallback OCR `PdfRenderer` + ML Kit; generazione PDF formattati con `android.graphics.pdf.PdfDocument`.
- **OCR & Visual Redaction**: ML Kit Text Recognition offline (`com.google.mlkit:text-recognition` bundled) + rilevamento fallback per bande di luminanza; redazione distruttiva diretta su `Bitmap` (`#000000` opaco) ed esportazione PNG senza EXIF o PDF rasterizzato piatto.
- **Nota Vocale Offline**: `SpeechRecognizer` con `EXTRA_PREFER_OFFLINE = true`.
- **Bolla Overlay & Share Sheet**: `FloatingOverlayService` (`TYPE_APPLICATION_OVERLAY`, `foregroundServiceType="specialUse"`) e `ShareReceiverActivity` (`ACTION_SEND`, `ACTION_PROCESS_TEXT`).
