#!/usr/bin/env python3
"""Build Quar AI nativo: Android APK, Linux, Windows, macOS.
UI nativa (Swing desktop / Activity Android), core Java condiviso, JRE incluso."""
import os, pathlib, shutil, subprocess, sys, tarfile, urllib.request, zipfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
BUILD = ROOT / "build"
DIST = ROOT / "dist"
JDK = pathlib.Path.home() / "tools" / "jdk17" / "bin"
SDK = pathlib.Path.home() / "tools" / "android-sdk"
BT = SDK / "build-tools" / "35.0.0"
ANDROID_JAR = SDK / "platforms" / "android-35" / "android.jar"
VERSION = "1.1.0"

def run(cmd, **kw):
    print("+", " ".join(str(c) for c in cmd))
    env = dict(os.environ)
    env["PATH"] = str(JDK) + os.pathsep + env.get("PATH", "")
    env["JAVA_HOME"] = str(JDK.parent)
    subprocess.run([str(c) for c in cmd], check=True, env=env, **kw)

def javac(out, sources, cp=None):
    out.mkdir(parents=True, exist_ok=True)
    cmd = [JDK / "javac", "-encoding", "UTF-8", "-d", out]
    if cp: cmd += ["-cp", cp]
    cmd += sources
    run(cmd)

def download(url, dest):
    if dest.exists() and dest.stat().st_size > 1_000_000:
        print("cache", dest.name)
        return dest
    print("scarico", url)
    dest.parent.mkdir(parents=True, exist_ok=True)
    req = urllib.request.Request(url, headers={"User-Agent": "QuarAI-build"})
    with urllib.request.urlopen(req, timeout=300) as r, open(dest, "wb") as f:
        shutil.copyfileobj(r, f, 1 << 20)
    print(dest.name, dest.stat().st_size // 1048576, "MB")
    return dest

def jre(os_name, arch):
    ext = "zip" if os_name == "windows" else "tar.gz"
    url = f"https://api.adoptium.net/v3/binary/latest/17/ga/{os_name}/{arch}/jre/hotspot/normal/eclipse"
    archive = download(url, BUILD / "jre" / f"temurin17-jre-{os_name}-{arch}.{ext}")
    dest = BUILD / "jre" / f"{os_name}-{arch}"
    if not dest.exists():
        dest.mkdir(parents=True)
        if ext == "zip":
            with zipfile.ZipFile(archive) as z: z.extractall(dest)
        else:
            with tarfile.open(archive) as t: t.extractall(dest)
    # cartella radice del JRE estratto
    roots = [p for p in dest.iterdir() if p.is_dir()]
    root = roots[0]
    # macOS: Contents/Home
    home = root / "Contents" / "Home"
    return home if home.exists() else root

def copy_jre(src, dst):
    if dst.exists(): shutil.rmtree(dst)
    shutil.copytree(src, dst, symlinks=True)
    # niente file legali enormi? teniamo tutto, è la licenza GPL+CE
    for p in dst.rglob("*.diz"):
        p.unlink()

def normalize_permissions(root):
    """Pacchetti installabili da utente normale: mai ereditare 2770/660 dal workspace."""
    root.chmod(0o755)
    for p in root.rglob("*"):
        if p.is_symlink():
            continue
        if p.is_dir():
            p.chmod(0o755)
        elif p.is_file():
            p.chmod(0o755 if os.access(p, os.X_OK) else 0o644)

def desktop_entry(exec_path, icon):
    return ("[Desktop Entry]\nVersion=1.0\nType=Application\n"
            "Name=Quar AI\nGenericName=AI Chat\n"
            "Comment=File cifrati Quar AI\n"
            f"TryExec={exec_path}\nExec={exec_path} %U\nIcon={icon}\n"
            "Terminal=false\nStartupNotify=true\n"
            "StartupWMClass=app-quar-ai-desktop-Main\n"
            "Categories=Network;Chat;Utility;\n")

def main():
    DIST.mkdir(exist_ok=True)
    core_src = sorted((ROOT / "core").rglob("*.java"))
    javac(BUILD / "core", core_src)
    desktop_src = sorted((ROOT / "desktop").rglob("*.java"))
    javac(BUILD / "desktop", desktop_src, cp=BUILD / "core")

    # jar desktop (core + UI)
    jar_dir = BUILD / "jar"
    if jar_dir.exists(): shutil.rmtree(jar_dir)
    shutil.copytree(BUILD / "core", jar_dir)
    shutil.copytree(BUILD / "desktop", jar_dir, dirs_exist_ok=True)
    shutil.copy(ROOT / "icon.png", jar_dir / "icon.png")  # logo dentro il jar per la UI desktop
    shutil.copy(ROOT / "web" / "index.html", jar_dir / "index.html")  # pagina Quar integrata, visibile offline
    manifest = BUILD / "MANIFEST.MF"
    manifest.write_text("Main-Class: app.nexiquar.quar.desktop.Main\n")
    jar = BUILD / "quar-ai.jar"
    run([JDK / "jar", "--create", "--file", jar, "--manifest", manifest, "-C", jar_dir, "."])
    print("jar", jar.stat().st_size // 1024, "KB")

    build_android()
    build_linux(jar)
    build_windows(jar)
    build_macos(jar)
    print("\nDIST:")
    for p in sorted(DIST.iterdir()):
        print(" ", p.name, round(p.stat().st_size / 1048576, 1), "MB")

def build_android():
    out = BUILD / "android"
    if out.exists(): shutil.rmtree(out)
    out.mkdir(parents=True)
    javac(out / "classes", sorted((ROOT / "android").rglob("*.java")),
          cp=f"{BUILD/'core'}:{ANDROID_JAR}")
    # dex: core + android
    dex_in = out / "dex-in"
    shutil.copytree(BUILD / "core", dex_in)
    shutil.copytree(out / "classes", dex_in, dirs_exist_ok=True)
    # jar temporaneo per d8
    tmp_jar = out / "classes.jar"
    run([JDK / "jar", "--create", "--file", tmp_jar, "-C", dex_in, "."])
    run([BT / "d8", "--lib", ANDROID_JAR, "--min-api", "26", "--output", out, tmp_jar])
    # risorse + manifest
    run([BT / "aapt2", "compile", "--dir", ROOT / "android" / "res", "-o", out / "res.zip"])
    unsigned = out / "unsigned.apk"
    assets = ROOT / "android" / "assets"
    assets.mkdir(exist_ok=True)
    shutil.copy(ROOT / "web" / "index.html", assets / "index.html")
    run([BT / "aapt2", "link", "-o", unsigned, "-I", ANDROID_JAR, "-A", assets,
         "--manifest", ROOT / "android" / "AndroidManifest.xml",
         "--min-sdk-version", "26", "--target-sdk-version", "35",
         "--version-code", "2", "--version-name", VERSION, out / "res.zip"])
    # aggiungi classes.dex
    with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED) as z:
        z.write(out / "classes.dex", "classes.dex")
    aligned = out / "aligned.apk"
    run([BT / "zipalign", "-f", "4", unsigned, aligned])
    keystore = BUILD / "quar-ai.keystore"
    if not keystore.exists():
        run([JDK / "keytool", "-genkeypair", "-keystore", keystore, "-alias", "nexiquar",
             "-keyalg", "RSA", "-keysize", "2048", "-validity", "10950",
             "-storepass", "quar-ai", "-keypass", "quar-ai",
             "-dname", "CN=Quar AI, O=Nexiquar, C=IT"])
    apk = DIST / f"Quar-AI-{VERSION}-Android.apk"
    run([BT / "apksigner", "sign", "--ks", keystore, "--ks-pass", "pass:quar-ai",
         "--key-pass", "pass:quar-ai", "--out", apk, aligned])
    run([BT / "apksigner", "verify", "--print-certs", apk])

def build_linux(jar):
    stage = BUILD / "linux" / "quar-ai"
    if stage.parent.exists(): shutil.rmtree(stage.parent)
    stage.mkdir(parents=True)
    copy_jre(jre("linux", "x64"), stage / "runtime")
    shutil.copy(jar, stage / "quar-ai.jar")
    shutil.copy(ROOT / "web" / "index.html", stage / "index.html")
    shutil.copy(ROOT / "icon.png", stage / "icon.png")
    launcher = stage / "quar-ai"
    launcher.write_text('#!/bin/sh\nSELF="$(readlink -f "$0" 2>/dev/null || echo "$0")"\nDIR="$(CDPATH= cd -- "$(dirname -- "$SELF")" && pwd)"\nexec "$DIR/runtime/bin/java" -jar "$DIR/quar-ai.jar" "$@"\n')
    launcher.chmod(0o755)
    (stage / "install.sh").write_text(
        '#!/bin/sh\nset -e\nSRC="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"\nDEST="$HOME/.local/share/quar-ai"\n'
        'mkdir -p "$DEST" "$HOME/.local/share/applications" "$HOME/.local/bin" "$HOME/.local/share/icons/hicolor/512x512/apps"\n'
        'cp -r "$SRC/." "$DEST/"\nchmod 755 "$DEST" "$DEST/quar-ai" "$DEST/runtime/bin/java"\nchmod 644 "$DEST/icon.png" "$DEST/quar-ai.jar"\n'
        'cp "$DEST/icon.png" "$HOME/.local/share/icons/hicolor/512x512/apps/quar-ai.png"\n'
        'ln -sf "$DEST/quar-ai" "$HOME/.local/bin/quar-ai"\n'
        'cat > "$HOME/.local/share/applications/quar-ai.desktop" <<EOF\n'
        '[Desktop Entry]\nVersion=1.0\nType=Application\nName=Quar AI\nGenericName=AI Chat\nComment=File cifrati Quar AI\n'
        'TryExec=$DEST/quar-ai\nExec=$DEST/quar-ai %U\nIcon=quar-ai\nTerminal=false\nStartupNotify=true\n'
        'StartupWMClass=app-quar-ai-desktop-Main\nCategories=Network;Chat;Utility;\nEOF\n'
        'chmod 644 "$HOME/.local/share/applications/quar-ai.desktop" "$HOME/.local/share/icons/hicolor/512x512/apps/quar-ai.png"\n'
        'command -v update-desktop-database >/dev/null 2>&1 && update-desktop-database "$HOME/.local/share/applications" >/dev/null 2>&1 || true\n'
        'command -v gtk-update-icon-cache >/dev/null 2>&1 && gtk-update-icon-cache -q -t "$HOME/.local/share/icons/hicolor" >/dev/null 2>&1 || true\n'
        'echo "Installato: cerca Quar AI nel menu applicazioni"\n')
    (stage / "install.sh").chmod(0o755)
    normalize_permissions(stage)
    tar_path = DIST / f"Quar-AI-{VERSION}-Linux-x64.tar.gz"
    with tarfile.open(tar_path, "w:gz") as t:
        t.add(stage, arcname="quar-ai")
    # .deb
    deb_root = BUILD / "deb"
    if deb_root.exists(): shutil.rmtree(deb_root)
    opt = deb_root / "opt" / "quar-ai"
    shutil.copytree(stage, opt, symlinks=True)
    apps = deb_root / "usr" / "share" / "applications"
    apps.mkdir(parents=True)
    (apps / "quar-ai.desktop").write_text(
        desktop_entry("/opt/quar-ai/quar-ai", "quar-ai"))
    icons = deb_root / "usr" / "share" / "icons" / "hicolor" / "512x512" / "apps"
    icons.mkdir(parents=True)
    shutil.copy(ROOT / "icon.png", icons / "quar-ai.png")
    pixmaps = deb_root / "usr" / "share" / "pixmaps"
    pixmaps.mkdir(parents=True)
    shutil.copy(ROOT / "icon.png", pixmaps / "quar-ai.png")
    (deb_root / "usr" / "local" / "bin").mkdir(parents=True)
    os.symlink("/opt/quar-ai/quar-ai", deb_root / "usr" / "local" / "bin" / "quar-ai")
    (deb_root / "DEBIAN").mkdir()
    installed_kb = sum(p.stat().st_size for p in deb_root.rglob("*") if p.is_file() and not p.is_symlink()) // 1024
    (deb_root / "DEBIAN" / "control").write_text(
        f"Package: quar-ai\nVersion: {VERSION}\nSection: net\nPriority: optional\n"
        "Architecture: amd64\nMaintainer: Nexiquar\n"
        f"Installed-Size: {installed_kb}\n"
        "Depends: libc6, libx11-6, libxext6, libxi6, libxrender1, libxtst6, libfreetype6, fontconfig\n"
        "Description: Quar AI nativo\n Chat NexiAgent e Altre AI con login Nexiquar e file cloud, app nativa.\n")
    postinst = deb_root / "DEBIAN" / "postinst"
    postinst.write_text(
        "#!/bin/sh\nset -e\n"
        "chmod 755 /opt /opt/quar-ai /opt/quar-ai/quar-ai /opt/quar-ai/runtime/bin/java 2>/dev/null || true\n"
        "chmod 644 /usr/share/applications/quar-ai.desktop /usr/share/icons/hicolor/512x512/apps/quar-ai.png /usr/share/pixmaps/quar-ai.png 2>/dev/null || true\n"
        "command -v update-desktop-database >/dev/null 2>&1 && update-desktop-database -q /usr/share/applications || true\n"
        "command -v gtk-update-icon-cache >/dev/null 2>&1 && gtk-update-icon-cache -q -t /usr/share/icons/hicolor || true\n"
        "exit 0\n")
    postrm = deb_root / "DEBIAN" / "postrm"
    postrm.write_text(
        "#!/bin/sh\nset -e\n"
        "command -v update-desktop-database >/dev/null 2>&1 && update-desktop-database -q /usr/share/applications || true\n"
        "command -v gtk-update-icon-cache >/dev/null 2>&1 && gtk-update-icon-cache -q -t /usr/share/icons/hicolor || true\n"
        "exit 0\n")
    normalize_permissions(deb_root)
    postinst.chmod(0o755); postrm.chmod(0o755)
    run(["dpkg-deb", "--build", "--root-owner-group", deb_root,
         DIST / f"Quar-AI-{VERSION}-Linux-x64.deb"])

def build_windows(jar):
    stage = BUILD / "windows" / "QuarAI"
    if stage.parent.exists(): shutil.rmtree(stage.parent)
    stage.mkdir(parents=True)
    copy_jre(jre("windows", "x64"), stage / "runtime")
    shutil.copy(jar, stage / "quar-ai.jar")
    shutil.copy(ROOT / "web" / "index.html", stage / "index.html")
    shutil.copy(ROOT / "icon.png", stage / "icon.png")
    shutil.copy(ROOT / "icon.ico", stage / "QuarAI.ico")
    (stage / "QuarAI.bat").write_text(
        '@echo off\r\nstart "" "%~dp0runtime\\bin\\javaw.exe" -jar "%~dp0quar-ai.jar"\r\n')
    (stage / "LEGGIMI.txt").write_text(
        "Quar AI per Windows\r\n"
        "Doppio clic su QuarAI.bat per avviare l'app nativa.\r\n"
        "Nessun browser, nessuna installazione Java richiesta (runtime incluso).\r\n")
    zip_path = DIST / f"Quar-AI-{VERSION}-Windows-x64.zip"
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as z:
        for p in sorted(stage.rglob("*")):
            if p.is_file() and not p.is_symlink():
                z.write(p, p.relative_to(stage.parent))

def build_macos(jar):
    for arch, label in [("aarch64", "AppleSilicon"), ("x64", "Intel")]:
        app = BUILD / f"macos-{label}" / "Quar AI.app"
        if app.parent.exists(): shutil.rmtree(app.parent)
        contents = app / "Contents"
        (contents / "MacOS").mkdir(parents=True)
        (contents / "Resources").mkdir(parents=True)
        shutil.copy(jar, contents / "Resources" / "quar-ai.jar")
        shutil.copy(ROOT / "web" / "index.html", contents / "Resources" / "index.html")
        shutil.copy(ROOT / "icon.png", contents / "Resources" / "icon.png")
        shutil.copy(ROOT / "icon.icns", contents / "Resources" / "QuarAI.icns")
        copy_jre(jre("mac", arch), contents / "Resources" / "runtime")
        launcher = contents / "MacOS" / "QuarAI"
        launcher.write_text(
            '#!/bin/sh\nDIR="$(cd "$(dirname "$0")/../Resources" && pwd)"\n'
            'exec "$DIR/runtime/bin/java" -jar "$DIR/quar-ai.jar" "$@"\n')
        launcher.chmod(0o755)
        (contents / "Info.plist").write_text(f"""<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>CFBundleName</key><string>Quar AI</string>
<key>CFBundleDisplayName</key><string>Quar AI</string>
<key>CFBundleIdentifier</key><string>app.nexiquar.quar</string>
<key>CFBundleVersion</key><string>{VERSION}</string>
<key>CFBundleShortVersionString</key><string>{VERSION}</string>
<key>CFBundleExecutable</key><string>QuarAI</string>
<key>CFBundleIconFile</key><string>QuarAI</string>
<key>CFBundlePackageType</key><string>APPL</string>
<key>LSMinimumSystemVersion</key><string>10.15</string>
<key>NSHighResolutionCapable</key><true/>
</dict></plist>
""")
        zip_path = DIST / f"Quar-AI-{VERSION}-macOS-{label}.zip"
        with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
            for p in sorted(app.rglob("*")):
                if p.is_file() and not p.is_symlink():
                    info = zipfile.ZipInfo(str(p.relative_to(app.parent)))
                    info.external_attr = (0o755 if os.access(p, os.X_OK) else 0o644) << 16
                    z.writestr(info, p.read_bytes(), compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)

if __name__ == "__main__":
    main()
