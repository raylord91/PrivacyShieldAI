# PrivacyShield AI

> **Privacy-First & Local-First Android AI Shield** (`it.privacyshield`)  
> Anonimizzazione, redazione visiva e re-idratazione bidirezionale **100% offline** con motore ibrido Deterministico + SLM on-device, database cifrato SQLCipher e sessioni effimere in RAM.

![Android](https://img.shields.io/badge/Platform-Android%20(API%2028--35)-0F4C81?style=flat-square)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4%20%2B%20Compose%20M3-4BA3FF?style=flat-square)
![Zero Cloud Egress](https://img.shields.io/badge/Network-Zero%20Cloud%20Egress%20(No%20INTERNET)-10B981?style=flat-square)
![Encryption](https://img.shields.io/badge/Vault-SQLCipher%204.x%20%2B%20Android%20Keystore-065F46?style=flat-square)
![License: MIT](https://img.shields.io/badge/License-MIT-blue?style=flat-square)

---

## Anteprima Schermate

| Workspace (Anonimizza & Privacy Score) | OCR Locale & Redaction Visiva | Sicurezza, Preferenze & Backup `.enc` |
| :---: | :---: | :---: |
| <img src="docs/screenshots/workspace.png" alt="Workspace PrivacyShield AI" width="240" /> | <img src="docs/screenshots/ocr_redaction.png" alt="OCR e Redaction Visiva" width="240" /> | <img src="docs/screenshots/security_config.png" alt="Sicurezza e Configurazione" width="240" /> |

*(Nota: gli screenshot mostrano l'interfaccia Material 3 dell'app in tema scuro ad alta leggibilità; l'app supporta inoltre tema chiaro, alto contrasto e tre scale tipografiche).*

---

## Perché PrivacyShield AI

Inviare documenti legali, sanitari, HR o finanziari a modelli LLM esterni espone dati personali (PII) e segreti aziendali. **PrivacyShield AI** agisce da barriera locale sul dispositivo:

1. **Zero Cloud Egress Reale**: `AndroidManifest.xml` non dichiara `android.permission.INTERNET` né `android:allowBackup`. Anche i trasporti HTTP di telemetria transitivi sono esclusi dal grafo Gradle.
2. **Avvio Pulito**: al primo avvio non esistono testi precompilati, sessioni di esempio, regole precaricate né voci di audit.
3. **Conformità GDPR Art. 25 & EU AI Act**: *Privacy by Design & by Default*, supervisione umana tramite anteprima interattiva con **Privacy Score (0–100)** e avvisi sui quasi-identificatori residui.

---

## Funzionalità Principali

### 1. Motore di Rilevamento Ibrido a Due Livelli & Coreference
- **Livello 1 — Validatori Deterministici Reali**:
  - **Codice Fiscale italiano**: validazione completa con tabella pesi pari/dispari e verifica del 16° carattere di controllo.
  - **Partita IVA italiana**: algoritmo Luhn / mod-10 su 11 cifre.
  - **IBAN IT / SEPA**: validazione ISO 7064 mod-97-10.
  - **Email, Telefoni IT/Internazionali, IPv4** (ottetti `0..255`), **API Key / JWT / Bearer Token**, **Date** (numeriche e con mesi testuali italiani) e **Importi monetari**.
- **Livello 2 — SLM On-Device & NER Italiano**:
  - Integrazione **MediaPipe Tasks GenAI** (`LlmInference`) per modello quantizzato locale `gemma-2b-it-gpu-int4.bin` se presente in `files/models/`.
  - Motore **NER lessicale/euristico italiano** per Nomi e Cognomi (`NOME_1`, `COGNOME_1`, `PERSONA_1`), Aziende ed Enti (`AZIENDA_1`), Indirizzi fisici (`INDIRIZZO_1`) e Ruoli/Cariche (`RUOLO_1`).
- **Coerenza Semantica (Coreference)** & **Priorità Sovrapposizioni**:
  - Se `"Mario Rossi"` appare poi come `"sig. Rossi"` o `"Mario"`, i tag restano coerenti nella sessione (`[NOME_1] [COGNOME_1]` → `[COGNOME_1]` / `[NOME_1]`).
  - Risoluzione conflitti rigorosa: `Manuale > Blacklist > Deterministico > SLM/NER`.

### 2. Sessioni Isolate, Cifrate & Effimere
- **Vault Cifrato**: ogni sessione ha ID tecnico (`CTX-YYYYMMDD-HHMM-XXXX`), codice breve (`#CTX:XXXX`), titolo rinominabile e dizionario bidirezionale salvato in **Room + SQLCipher 4.x** con chiave casuale a 256 bit protetta da **Android Keystore**.
- **Modalità Effimera ("Usa e getta")**: vive esclusivamente in RAM volatile (`EphemeralMemoryStore`), non viene mai scritta su SQLCipher né sull'Audit Log, si autodistrugge allo scadere del TTL configurabile (`5m / 15m / 30m`) o alla chiusura/distruzione istantanea.
- **Re-idratazione Tollerante**: riconosce automaticamente la sessione tramite `#CTX:XXXX` o massima sovrapposizione dei tag e ripristina i placeholder anche se alterati dall'LLM (`[PERSONA_1]`, `persona_1`, `**PERSONA_1**`, `{PERSONA_1}`, `<PERSONA_1>`) incluse le date soggette a **Date Shifting** (`+7 / +14 / +30 / +90` giorni).

### 3. Feature Native Android Avanzate
- **Documenti `.docx`, `.pdf`, `.md`, `.txt`**: importazione ed esportazione OOXML nativa (paragrafi, grassetti/corsivi e tabelle) e PDF (`pdfbox-android` + fallback `PdfRenderer`/OCR in ingresso; `android.graphics.pdf.PdfDocument` in uscita).
- **OCR Locale & Redaction Visiva Irreversibile**: estrazione testo offline tramite **ML Kit Text Recognition** (con fallback per bande di luminanza), Canvas interattivo per attivare o disegnare rettangoli neri `#000000` bruciati direttamente sui pixel del `Bitmap` ed esportazione in **PNG privo di metadati EXIF** o **PDF rasterizzato piatto**.
- **Note Vocali Offline → Anonimizzazione in 1 Step**: trascrizione locale con `SpeechRecognizer` (`EXTRA_PREFER_OFFLINE`) e anteprima anonimizzata immediata.
- **Bolla Overlay Rapida & Share Sheet**: `FloatingOverlayService` (`TYPE_APPLICATION_OVERLAY`, compatibile Android 14+) per anonimizzare, re-idratare o svuotare gli appunti sopra ChatGPT, Claude, Gemini o Email, oltre a `ShareReceiverActivity` per `ACTION_SEND` e `ACTION_PROCESS_TEXT`.

---

## Sicurezza End-User & Accessibilità

- **Onboarding Wizard in 3 Step**: Informativa GDPR Art. 25 / EU AI Act → Creazione obbligatoria PIN a 6 cifre (salt casuale + `PBKDF2WithHmacSHA256`) → Biometria (`BiometricPrompt`) e Bolla Overlay.
- **LockScreen & Wipe di Emergenza**: sblocco PIN/biometrico e distruzione totale locale a doppia conferma.
- **Backup Offline `.enc`**: esportazione e ripristino di archivi cifrati con passphrase personale (`PBKDF2WithHmacSHA256` + `AES-256-GCM`).
- **Auto-Wipe Appunti**: timer visibile (`15s / 30s / 60s`) con `ClipboardManager.clearPrimaryClip()` ed `EXTRA_IS_SENSITIVE`.
- **Accessibilità**: 3 scale font (`Compatto / Standard / Grande`), **Alto Contrasto**, **Etichette estese sui badge**, **Riduci animazioni** e tema Chiaro/Scuro/Sistema.

---

## Architettura del Progetto

```text
app/src/main/java/it/privacyshield/
├── domain/model/        # Entità, Preset, Categorie PII, Risultati Privacy Score & Backup
├── security/            # KeystoreCryptoManager, SecurityPreferences, BiometricHelper
├── data/
│   ├── local/           # Room Entities, DAO e PrivacyShieldDatabase (SQLCipher 4.x)
│   ├── ephemeral/       # EphemeralMemoryStore (RAM volatile con TTL)
│   └── repository/      # PrivacyRepository, Audit Log e Backup .enc
├── engine/              # DeterministicValidators, ItalianNerEngine, LocalSlmEngine, PrivacyEngine
├── nativefeature/       # DocumentProcessor, OcrRedactionManager, ClipboardSecurityManager,
│                        # FloatingOverlayService, ShareReceiverActivity
└── ui/
    ├── theme/           # Palette, Font locali (Space Grotesk, Plus Jakarta Sans, JetBrains Mono)
    ├── components/      # PinKeypad accessibile
    ├── viewmodel/       # MainViewModel (StateFlow & Coroutines)
    └── screens/         # Onboarding, Lock, Workspace, OCR Redaction, Voice Note, History, Rules, Config
```

---

## Compilazione & Test

```bash
# Compilazione APK Debug
./gradlew assembleDebug

# Compilazione APK Release
./gradlew assembleRelease

# Esecuzione unit test e test Robolectric (inclusa verifica assenza permesso INTERNET)
./gradlew :app:testDebugUnitTest
```

## Documentazione Aggiuntiva

- [Manuale Utente](docs/USER_MANUAL.md)
- [Manuale Tecnico](docs/TECHNICAL_MANUAL.md)

---

## Licenza Open Source & Disclaimer (Progetto Didattico)

- **Licenza Open Source**: Questo progetto è distribuito sotto licenza **[MIT License](LICENSE)**. Il codice sorgente può essere studiato, modificato e ridistribuito secondo i termini previsti dalla licenza MIT.
- **Finalità Didattica & Esonero di Responsabilità**: **PrivacyShield AI** nasce esclusivamente come **progetto didattico e dimostrativo** dedicato alle architetture *Privacy-First* e *Local-First AI* su Android. Il software è fornito *"così com'è"* (*"AS IS"*), senza garanzie esplicite o implicite di completezza nel rilevamento dei dati personali (PII) o di idoneità a specifici contesti professionali o legali. **L'autore si esonera espressamente da qualsiasi responsabilità** derivante da un uso scorretto, improprio, illecito o non conforme alle normative vigenti, nonché da eventuali errori di mascheramento o esposizioni di dati: la verifica finale dei contenuti anonimizzati prima dell'invio o condivisione con terze parti resta sotto l'esclusiva responsabilità dell'utente.

