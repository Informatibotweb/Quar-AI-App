# Quar AI — app nativa Nexiquar

App **nativa** (niente browser, niente WebView) per **Linux, Windows, Android,
macOS Intel e macOS Apple Silicon**. Stessa Quar AI del sito, come vera app:
UI Swing desktop / Activity Android, core Java condiviso, runtime incluso.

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
- **Liquid Glass**: aurora, pannelli vetro con riflessi/bordo luminoso
  (Android: backdrop blur reale dal motore Glass delle Mini), logo liquid
  glass senza sfondo nero ovunque.

## Download
Release GitHub `Informatibotweb/Quar-AI-App`:
- Linux: `.deb` installabile con logo nel menu, oppure tar.gz con install.sh
- Windows: zip con runtime, avvio `QuarAI.bat` (non firmato)
- macOS Apple Silicon / Intel: `.app` in zip (non firmata: tasto destro → Apri)
- Android: APK firmato, minSdk 26

## Build
`python3 tools/build.py` — JDK 17 + Android SDK in `~/tools`, JRE Temurin 17
inclusi nei pacchetti desktop.
