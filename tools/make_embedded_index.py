#!/usr/bin/env python3
"""Genera web/index.html: copia integrata nell'app della pagina Quar AI
(repo Informatibotweb/Nexiquar-Quar-AI, index.html + cloud js inline).

Trasformazioni obbligatorie:
- rimuove le chiavi hardcoded (Groq ecc.): nell'app non viaggiano segreti;
- rimuove lo script CDN pdf.js (offline deve vedersi tutto senza rete);
- inline nexioffice-cloud.js e quar-cloud-files.js;
- tema Liquid Glass vero (backdrop-filter blur+saturate, bordi stondati,
  riflessi speculari) sopra il design originale della pagina;
- banner offline: la pagina si vede e le chat locali restano, l'AI
  risponde solo quando torna internet.
Uso: make_embedded_index.py index.html nexioffice-cloud.js quar-cloud-files.js
"""
import pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent

GLASS_CSS = """
/* ═══ Quar AI app — Liquid Glass vero sopra il design della pagina ═══ */
body{background:
 radial-gradient(900px 600px at 12% 8%,rgba(0,200,255,.35),transparent 60%),
 radial-gradient(1000px 700px at 88% 90%,rgba(255,0,170,.28),transparent 60%),
 radial-gradient(700px 500px at 65% 5%,rgba(130,80,255,.38),transparent 60%),
 linear-gradient(135deg,#1b0b3d,#0a2a4a 70%)!important;color:#f4f6ff}
:root{--txt:#f4f6ff;--txt2:#c9d4f2;--txt3:#93a3cc;--bg:transparent;
 --surface:rgba(255,255,255,.10);--surface2:rgba(255,255,255,.14);
 --border:rgba(255,255,255,.28);--border2:rgba(255,255,255,.16);
 --icon-bg:rgba(255,255,255,.16);--input-bg:rgba(255,255,255,.12);
 --hover:rgba(255,255,255,.14);--user-bg:rgba(124,92,255,.35);
 --user-bdr:rgba(255,255,255,.30);--radius:26px}
#sidebar{margin:14px 0 14px 14px;border-radius:30px;background:rgba(255,255,255,.10);
 backdrop-filter:saturate(180%) blur(28px);-webkit-backdrop-filter:saturate(180%) blur(28px);
 border:1px solid rgba(255,255,255,.32);
 box-shadow:inset 0 1px 0 rgba(255,255,255,.55),inset 0 -18px 30px rgba(255,255,255,.06),0 24px 60px rgba(0,0,20,.45)}
#main{background:transparent}
.input-box{border-radius:32px!important;background:rgba(255,255,255,.13)!important;
 backdrop-filter:saturate(180%) blur(28px);-webkit-backdrop-filter:saturate(180%) blur(28px);
 border:1px solid rgba(255,255,255,.38)!important;
 box-shadow:inset 0 1px 0 rgba(255,255,255,.6),0 18px 44px rgba(0,0,20,.4)!important}
#user-input{color:#fff}#user-input::placeholder{color:#b9c6ea}
.chip{border-radius:999px!important;background:rgba(255,255,255,.12)!important;color:#eef2ff!important;
 backdrop-filter:blur(18px) saturate(160%);border:1px solid rgba(255,255,255,.32)!important;
 box-shadow:inset 0 1px 0 rgba(255,255,255,.5)}
.chip:hover{background:rgba(255,255,255,.22)!important}
.bubble-user{border-radius:26px 26px 8px 26px!important;
 backdrop-filter:blur(18px) saturate(160%);box-shadow:inset 0 1px 0 rgba(255,255,255,.45)}
.bubble-ai{border-radius:26px!important;background:rgba(255,255,255,.09);
 backdrop-filter:blur(18px) saturate(160%);border:1px solid rgba(255,255,255,.20);
 box-shadow:inset 0 1px 0 rgba(255,255,255,.4)}
.chat-item,.btn-visione,.btn-new,.menu-item{border-radius:16px!important}
.chat-search input{border-radius:999px!important;background:rgba(255,255,255,.12)!important;color:#fff}
.settings-card,.ai-modal,.account-card{border-radius:30px!important;
 background:rgba(30,24,70,.55)!important;backdrop-filter:saturate(180%) blur(32px);
 -webkit-backdrop-filter:saturate(180%) blur(32px);
 border:1px solid rgba(255,255,255,.34)!important;
 box-shadow:inset 0 1px 0 rgba(255,255,255,.55),0 30px 70px rgba(0,0,20,.5)!important}
button{transition:transform .18s cubic-bezier(.34,1.56,.64,1)}
button:active{transform:scale(.96)}
#send-btn{border-radius:50%!important;background:linear-gradient(135deg,#7c5cff,#00b4ff)!important;
 box-shadow:inset 0 1px 0 rgba(255,255,255,.65),0 10px 24px rgba(80,60,255,.5)}
#quar-offline{position:fixed;left:50%;top:16px;transform:translate(-50%,-90px);z-index:9999;
 padding:11px 20px;border-radius:999px;font:600 13.5px system-ui,sans-serif;color:#fff;
 background:rgba(255,159,10,.28);border:1px solid rgba(255,210,130,.75);
 backdrop-filter:saturate(180%) blur(24px);-webkit-backdrop-filter:saturate(180%) blur(24px);
 box-shadow:inset 0 1px 0 rgba(255,255,255,.6),0 16px 40px rgba(0,0,20,.45);
 transition:transform .45s cubic-bezier(.34,1.4,.64,1);pointer-events:none;text-align:center;max-width:92vw}
#quar-offline.show{transform:translate(-50%,0)}
"""

OFFLINE_JS = """
<script>
/* Quar AI app: pagina integrata, visibile anche offline. */
(function(){
  try{ if(!navigator.onLine && !localStorage.getItem("qn_account"))
         localStorage.setItem("qn_anon_ok","1"); }catch(e){}
  function banner(){
    var b=document.getElementById("quar-offline");
    if(!b){ b=document.createElement("div"); b.id="quar-offline";
      b.textContent="📴 Sei offline — la pagina si vede e le chat restano, l'AI risponde quando torna internet";
      document.body.appendChild(b); }
    b.classList.toggle("show", !navigator.onLine);
  }
  addEventListener("online",banner); addEventListener("offline",banner);
  if(document.readyState==="loading") addEventListener("DOMContentLoaded",banner); else banner();
})();
</script>
"""

def main():
    src, cloud1, cloud2 = (pathlib.Path(p).read_text(encoding="utf-8") for p in sys.argv[1:4])
    h = src
    # niente segreti nell'app
    h = re.sub(r"gsk_[A-Za-z0-9]+", "", h)
    h = re.sub(r"sk-[A-Za-z0-9_-]{20,}", "", h)
    h = re.sub(r"hf_[A-Za-z0-9]{20,}", "", h)
    h = re.sub(r"\b\d{8,}:[A-Za-z0-9_-]{30,}\b", "", h)
    # niente CDN: offline la pagina deve aprirsi intera
    h = re.sub(r'<script src="https://cdnjs[^"]*"></script>', "", h)
    h = h.replace("const pdf = await pdfjsLib.getDocument",
                  "if (typeof pdfjsLib === 'undefined') throw new Error('Lettura PDF non disponibile offline nell\\'app');\n      const pdf = await pdfjsLib.getDocument")
    # cloud js inline (niente file esterni)
    h = h.replace('<script src="nexioffice-cloud.js"></script>',
                  "<script>\n" + cloud1.replace("</script", "<\\/script") + "\n</script>")
    h = h.replace('<script src="quar-cloud-files.js"></script>',
                  "<script>\n" + cloud2.replace("</script", "<\\/script") + "\n</script>")
    # tema vetro + banner offline
    h = h.replace("</head>", "<style>" + GLASS_CSS + "</style></head>", 1)
    h = h.replace("</body>", OFFLINE_JS + "</body>", 1)
    out = ROOT / "web" / "index.html"
    out.parent.mkdir(exist_ok=True)
    out.write_text(h, encoding="utf-8")
    print(out, len(h))

if __name__ == "__main__":
    main()
