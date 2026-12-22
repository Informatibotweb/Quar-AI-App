# Quar AI — app nativa Nexiquar

App per **Linux, Windows, Android, macOS Intel e macOS Apple Silicon**.
La vera pagina Quar (`index.html` del repo Nexiquar-Quar-AI, ripulita dalle
chiavi hardcoded e dai CDN) è **integrata nell'app**: su Android è
l'interfaccia, su desktop si apre dal pulsante "Pagina Quar (offline)".
**Offline la pagina si vede intera con le chat locali; l'AI risponde solo
quando torna internet** (banner nella pagina e pillola 📴 su desktop).

## Funzioni
- **NexiAgent**: AI ufficiale Nexiquar (nucleo da zero + moduli gratuiti),
  chat diretta con lo Space Hugging Face `Nexiquar/Nexiquar-LLM-Zero`, €0.
- **Altre AI**: catalogo live degli Spaces Hugging Face (Gradio), ricerca e
  chat dentro Quar senza interfaccia HF. Gli Spaces non compatibili con la
  chat danno errore onesto; quelli a pagamento non vengono mai chiamati.
- **Login Nexiquar**: stesso account di NexiCloud/Drive (indice Telegram,
  password account). Nessuna password salvata nell'app.
- **☁ File Nexiquar Cloud**: picker dei tuoi file Drive, download e
  decifratura AES-256-GCM sul dispositivo, testo estratto (txt/md/csv/json/
  html/docx/pptx/xlsx/odt/ods/odp) e allegato alla domanda per l'AI.
- **Liquid Glass vero**: aurora, backdrop blur reale (CSS `backdrop-filter`
  nella pagina integrata; su desktop ogni pannello campiona e sfoca
  l'aurora dietro di sé), bordi stondati ovunque, riflessi speculari,
  logo liquid glass senza sfondo nero.

## Download
Release GitHub `Informatibotweb/Quar-AI-App`:
- Linux: `.deb` installabile con logo nel menu, oppure tar.gz con install.sh
- Windows: zip con runtime, avvio `QuarAI.bat` (non firmato)
- macOS Apple Silicon / Intel: `.app` in zip (non firmata: tasto destro → Apri)
- Android: APK firmato, minSdk 26

## Build
`python3 tools/build.py` — JDK 17 + Android SDK in `~/tools`, JRE Temurin 17
inclusi nei pacchetti desktop.
