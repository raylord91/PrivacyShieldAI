# Manuale Utente — PrivacyShield AI

## 1. Primo Avvio & Onboarding
Al primo avvio, **PrivacyShield AI** parte in stato completamente pulito (nessun testo precaricato, nessuna sessione, nessuna regola o log di esempio).

1. **Informativa Privacy, GDPR & EU AI Act**: Illustra il funzionamento 100% offline, l'assenza di connessione di rete, le sessioni effimere in RAM e il principio di supervisione umana.
2. **Creazione PIN a 6 cifre**: Imposta un PIN personale obbligatorio per proteggere l'accesso all'app e alle sessioni cifrate.
3. **Biometria & Bolla Overlay**: Attiva opzionalmente lo sblocco biometrico (impronta/volto) e concedi il permesso di sovrapposizione per utilizzare la Bolla Rapida sopra altre app.

## 2. Workspace (Anonimizza & Re-idrata)
- **Selettore Modalità**: passa rapidamente tra **Anonimizza** e **Re-idrata**, e tra **Input** e **Anteprima** interattiva.
- **Preset di Protezione**:
  - **Leggero**: solo identificativi tecnici e finanziari (CF, P.IVA, IBAN, Email, Telefoni, IPv4, API Key/Token).
  - **Standard**: identificativi tecnici/finanziari + Persone, Aziende/Enti e Ruoli.
  - **Massimo (GDPR)**: tutte le categorie + Date Shifting coerente opzionale.
  - **Custom**: categorie personalizzate dalla scheda Regole.
- **Modalità Effimera ("Usa e getta")**: attiva l'interruttore dedicato per lavorare esclusivamente in memoria RAM volatile senza salvare nulla nel database né nell'Audit Log.
- **Sorgenti di Input**:
  - Incolla testo diretto
  - Importa file `.txt`, `.md`, `.docx`, `.pdf`
  - **OCR & Redaction Visiva**: seleziona un'immagine, estrai il testo offline oppure traccia/attiva rettangoli neri irreversibili sui dati sensibili ed esporta un PNG senza metadati EXIF o un PDF piatto.
  - **Nota Vocale Offline**: detta un appunto vocale offline per ottenere testo già anonimizzato pronto da inserire.
- **Anteprima Interattiva & Privacy Score**:
  - Visualizza il testo con evidenziazione cromatica per categoria.
  - Tocca un chip per cambiare categoria, unire due tag, ripristinare un falso positivo (o aggiungerlo in Whitelist).
  - Usa il campo rapido per taggare manualmente termini non rilevati.
  - Controlla il **Privacy Score (0–100)** e gli avvisi sui quasi-identificatori residui.
- **Copia Sicura & Auto-Wipe**: copia il testo anonimizzato (con o senza footer `#CTX:XXXX`); un timer visibile svuoterà automaticamente gli appunti allo scadere del tempo impostato.
- **Re-idratazione**: incolla la risposta ricevuta dall'LLM; l'app rileva automaticamente la sessione tramite `#CTX:XXXX` o sovrapposizione dei tag, ripristina i valori reali (anche se i tag sono stati formattati in Markdown o alterati dall'LLM) evidenziandoli in verde e segnalando eventuali tag sconosciuti in rosso.

## 3. Cronologia & Dizionario
- Cerca le sessioni per titolo, codice `#CTX:XXXX` o valore reale.
- Rinomina, apri nel Workspace, clona il dizionario per nuovi turni di follow-up sullo stesso cliente, modifica manualmente i singoli tag o elimina le sessioni.

## 4. Regole Globali
- **Blacklist**: termini o pattern da mascherare sempre con priorità superiore ai rilevatori automatici.
- **Whitelist**: termini da non mascherare mai.
- **Date Shifting**: attiva lo spostamento coerente delle date (`+7`, `+14`, `+30`, `+90` giorni).
- **Categorie Preset Custom**: seleziona le categorie attive per il preset personalizzato.

## 5. Sicurezza & Configurazione
- **Accessibilità**: regola la scala dei font (Compatto, Standard, Grande), attiva Alto Contrasto, Etichette Estese sui badge, Riduci Animazioni e Tema Scuro.
- **Preferenze Operative**: configura Bolla Overlay, preset predefinito, inclusione footer `#CTX:ID`, timer auto-wipe appunti (`15s` / `30s` / `60s`) e TTL sessioni effimere (`5m` / `15m` / `30m`).
- **Backup & Ripristino Offline (`.enc`)**: esporta o importa archivi cifrati localmente con passphrase personale.
- **Registro Attività Locale & Wipe Totale**: consulta l'audit log privacy-safe (privo di PII in chiaro) oppure distruggi istantaneamente tutti i dati locali.
- **Licenza & Disclaimer**: consulta nella stessa sezione i termini della licenza Open Source MIT e l'informativa sul carattere didattico del progetto.

## 6. Licenza Open Source & Disclaimer (Progetto Didattico)
- **Licenza Open Source**: PrivacyShield AI è rilasciato sotto licenza open source **MIT** (`LICENSE`).
- **Progetto Didattico ed Esonero di Responsabilità**: L'applicazione è realizzata a scopo **didattico e dimostrativo** e viene fornita *"così com'è"* senza garanzie. L'autore **si esonera da ogni responsabilità** per qualsiasi uso scorretto, improprio o non verificato dell'app e per eventuali conseguenze derivanti dalla condivisione di documenti elaborati dall'utente.

