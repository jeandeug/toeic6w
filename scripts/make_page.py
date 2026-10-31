"""Turn the published artifact page into the app's WebView page.

Changes: full HTML skeleton, state stored natively through the Android bridge,
plan exported to native code for the notification, screen-time row in the header.
"""
import json
import os
import sys
from datetime import datetime, timedelta, timezone

src, dst = sys.argv[1], sys.argv[2]
extra_path = os.path.join(os.path.dirname(os.path.abspath(src)), "extra.json")
EXTRA = json.load(open(extra_path, encoding="utf-8")) if os.path.exists(extra_path) else {}
STAMP = datetime.now(timezone(timedelta(hours=9))).strftime("%m/%d %H:%M")
s = open(src, encoding="utf-8").read()


def rep(old, new, count=1):
    global s
    if s.count(old) != count:
        raise SystemExit(f"patch target found {s.count(old)}x, expected {count}: {old[:60]!r}")
    s = s.replace(old, new)


# storage through the native bridge
rep(
    "try{store=JSON.parse(localStorage.getItem(LSK)||'{}')||{}}catch(e){store={}}\n"
    "const persistLocal=()=>{try{localStorage.setItem(LSK,JSON.stringify(store))}catch(e){}};",
    "const NATIVE=typeof window.Android!=='undefined';\n"
    "const EXTRA=" + json.dumps(EXTRA, ensure_ascii=False) + ",PAGE_STAMP=" + json.dumps(STAMP) + ";\n"
    "const loadStore=()=>{try{return JSON.parse(NATIVE?(Android.load()||'{}'):(localStorage.getItem(LSK)||'{}'))||{}}catch(e){return {}}};\n"
    "store=loadStore();\n"
    "const persistLocal=()=>{try{if(NATIVE)Android.save(JSON.stringify(store));else localStorage.setItem(LSK,JSON.stringify(store))}catch(e){}};",
)

# screen time row in the top bar
rep(
    '      <span class="sub" id="todaylabel"></span>\n    </div>',
    '      <span class="sub" id="todaylabel"></span>\n    </div>\n'
    '    <button class="st" id="st" hidden></button>',
)
rep(
    "@media (prefers-reduced-motion:reduce)",
    ".st{display:flex;align-items:center;gap:6px;font-size:var(--fs-s);color:var(--muted);text-align:left;width:100%}\n"
    ".st .meter{max-width:120px}.st.over{color:var(--warn)}.st.over .meter i{background:var(--warn)}\n"
    "@media (prefers-reduced-motion:reduce)",
)
rep(
    "  document.querySelectorAll('.tab').forEach(b=>b.setAttribute('aria-selected',String(b.dataset.tab===tab)));\n}",
    "  document.querySelectorAll('.tab').forEach(b=>b.setAttribute('aria-selected',String(b.dataset.tab===tab)));\n"
    "  screenRow();\n}\n"
    "function screenRow(){\n"
    "  const el=$('#st');if(!NATIVE){el.hidden=true;return}\n"
    "  let m=-1;try{m=Android.screenMinutes()}catch(e){}\n"
    "  el.hidden=false;\n"
    "  const LIM=EXTRA.limitMin||240;\n"
    "  if(m<0){el.className='st';el.innerHTML='화면 시간 보기: 눌러서 \\'사용 정보 접근\\' 허용';el.onclick=()=>{try{Android.openUsageSettings()}catch(e){}};return}\n"
    "  const hm=x=>Math.floor(x/60)+':'+String(x%60).padStart(2,'0');\n"
    "  el.onclick=null;el.className='st'+(m>=LIM?' over':'');\n"
    "  el.innerHTML='<span>오늘 화면 약 <b class=\"num\">'+hm(m)+'</b> / '+hm(LIM)+'</span><span class=\"meter\"><i style=\"width:'+Math.min(100,Math.round(m/LIM*100))+'%\"></i></span>'+(m>=LIM?'<span>초과</span>':'');\n"
    "}",
)

# hand the plan to native code; reload state when the app comes back to the front
rep(
    "\nrender();\n\n/* ---------- shared store ---------- */",
    "\nrender();\n"
    "function exportPlan(){\n"
    "  const pack=p=>{const a=[];for(const b of p.blocks)for(const x of b.items)a.push({id:x.id,t:x.text,time:b.time});return a};\n"
    "  return {...EXTRA,start:START,exam:EXAM,last:LAST,pri:PRI,prep:{head:PREP.head,items:pack(PREP)},\n"
    "    days:DAYS.map((d,i)=>{const p=plan(i+1);return {d,n:i+1,w:weekOf(i+1),head:p.head,chip:p.chip,items:pack(p)}})};\n"
    "}\n"
    "if(NATIVE){\n"
    "  try{Android.setPlan(JSON.stringify(exportPlan()))}catch(e){}\n"
    "  $('#sync').textContent='기록은 이 폰에 저장됩니다 · 업데이트 '+PAGE_STAMP;\n"
    "  window.__reload=()=>{store=loadStore();const t=seoulToday();if(t!==TODAY){TODAY=t;viewKey=defaultKey()}render()};\n"
    "}\n\n/* ---------- shared store ---------- */",
)

page = (
    "<!doctype html>"
    "<!--toeic6w-page-->"
    "<html lang=\"ko\"><head><meta charset=\"utf-8\">"
    "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,viewport-fit=cover\">"
    "<style>:root{color-scheme:light}body{margin:0;font:14px system-ui,sans-serif}[hidden]{display:none!important}</style>"
    "</head><body>" + s + "</body></html>"
)
open(dst, "w", encoding="utf-8").write(page)
print("ok", len(page))
