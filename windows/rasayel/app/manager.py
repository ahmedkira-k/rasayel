"""The "manage verses & settings" window (pywebview + WebView2, so Arabic/RTL renders right).

Runs as its own process (`rasayel --manage`): pywebview needs the main thread,
and the tray keeps its own. The two share only state.json; the tray notices the
file changed and re-plans.
"""
from __future__ import annotations

import json
import re

import webview

from rasayel.app.store import Store, data_dir
from rasayel.core import merge
from rasayel.core.ids import VerseRef, parse
from rasayel.core.quran import Quran, display, is_mark

TIME = re.compile(r"^([01]?[0-9]|2[0-3]):[0-5][0-9]$")
# The settings the manager window owns. "active" is not one of them: it has its own call
# (set_active) and is also switched from the tray.
SETTINGS_KEYS = ("mode", "interval_minutes", "quiet_enabled", "quiet_start", "quiet_end",
                 "fixed_times", "random_start", "random_end", "random_count", "random_min_gap", "theme")


class Api:
    def __init__(self, focus: str | None):
        self.store = Store()
        self.q = Quran(data_dir())
        self._focus = focus
        with self.store.edit() as st:
            self.fresh = merge.new_ids(self.store.catalog, Store.user(st))
            u = Store.user(st)
            merge.mark_seen(self.store.catalog, u)
            st["user"] = u.to_dict()

    def focus_payload(self):
        if self._focus and self._focus.startswith("v:"):
            return self.focus(self._focus[2:])
        return None

    def _card(self, vid: str) -> dict:
        return {"id": vid, "label": self.q.label(vid), "text": self.q.text(vid), "new": vid in self.fresh}

    def init(self) -> dict:
        st = self.store.load()
        f = self.focus_payload()
        return {"settings": st["settings"], "surahs": self.q.surahs, "focus": f, "log": st.get("log", []),
                "startup": _startup_enabled()}

    def focus(self, vid: str) -> dict:
        ref = parse(vid)
        return {"label": self.q.label(ref), "words": self.q.ayah(ref.surah, ref.start).split(" "),
                "from": ref.word_from, "to": ref.word_to, "text": self.q.text(ref)}

    def next_fire(self) -> str:
        from datetime import date, datetime, timedelta

        from rasayel.core.schedule import next_fire
        st = self.store.load()
        if not st["settings"].get("active", True):
            return ""
        t = next_fire(datetime.now(), st["settings"], Store.last_fire(st))
        day = {date.today(): "النهارده", date.today() + timedelta(days=1): "بكرة"}.get(t.date(), f"{t.day}/{t.month}")
        h = t.hour % 12 or 12
        return f"{day} {h}:{t.minute:02d} {'ص' if t.hour < 12 else 'م'}"

    def log(self) -> list[str]:
        return self.store.load().get("log", [])

    def verses(self) -> list[dict]:
        st = self.store.load()
        return [self._card(v) for v in merge.active_ids(self.store.catalog, Store.user(st))]

    def _edit(self, fn) -> list[dict]:
        with self.store.edit() as st:
            u = Store.user(st)
            fn(u)
            st["user"] = u.to_dict()
        return self.verses()

    def remove(self, vid: str):
        return self._edit(lambda u: merge.remove(self.store.catalog, u, vid))

    def add(self, vid: str):
        if not self.q.is_valid(parse(vid)):
            raise ValueError("bad verse")
        return self._edit(lambda u: merge.add(self.store.catalog, u, vid))

    def restore(self):
        return self._edit(merge.restore_defaults)

    def search(self, text: str) -> list[dict]:
        return [{"s": s, "a": a, "label": f"{self.q.surah_name(s)} · {a}", "text": display(self.q.ayah(s, a))}
                for s, a in self.q.search(text)]

    def surah(self, n: int) -> list[str]:
        return [display(self.q.ayah(n, a)) for a in range(1, self.q.surahs[n - 1]["ayat"] + 1)]

    def preview(self, s: int, a: int, end: int, wf: int | None, wt: int | None) -> dict:
        ref = VerseRef(s, a, a, wf, wt) if wf else VerseRef(s, a, max(a, end))
        words = self.q.ayah(s, a).split(" ")
        return {"id": ref.to_id(), "label": self.q.label(ref), "text": self.q.text(ref),
                "words": words, "marks": [is_mark(w) for w in words], "max": self.q.surahs[s - 1]["ayat"]}

    def save_settings(self, s: dict) -> bool:
        # Only what this screen edits. The page sends its whole (possibly old) copy of the
        # settings, so e.g. a stale "active" must not undo a switch-off done from the tray.
        s = {k: v for k, v in s.items() if k in SETTINGS_KEYS}
        for k in SETTINGS_KEYS:
            if k not in s:
                raise ValueError(k)
        for k in ("quiet_start", "quiet_end", "random_start", "random_end"):
            if not TIME.match(str(s.get(k, ""))):
                raise ValueError(k)
        if s.get("theme", "system") not in ("system", "light", "dark"):
            raise ValueError("theme")
        if s["mode"] == "fixed" and not (s["fixed_times"] and all(TIME.match(t) for t in s["fixed_times"])):
            raise ValueError("fixed_times")
        norm = lambda t: t.zfill(5)  # noqa: E731
        for k in ("quiet_start", "quiet_end", "random_start", "random_end"):
            s[k] = norm(s[k])
        s["fixed_times"] = [norm(t) for t in s["fixed_times"]]
        from rasayel.core.schedule import max_random_count
        s["random_count"] = max(1, min(int(s.get("random_count", 3)), max_random_count(s["random_start"], s["random_end"])))
        with self.store.edit() as st:
            st["settings"] = {**st["settings"], **s}
        return True

    def set_active(self, on: bool) -> bool:
        from datetime import datetime
        with self.store.edit() as st:
            st["settings"]["active"] = bool(on)
            if on:
                st["last_fire"] = datetime.now().isoformat(timespec="minutes")
        return bool(on)

    def set_startup(self, on: bool) -> bool:
        from rasayel.app import system
        system.set_startup(on)
        return system.startup_enabled()


def _startup_enabled() -> bool:
    try:
        from rasayel.app import system
        return system.startup_enabled()
    except Exception:
        return False


HTML = r"""<!doctype html><html lang="ar" dir="rtl" data-theme="system"><head><meta charset="utf-8">
<style>
@font-face{font-family:"Amiri Quran";src:url(data:font/ttf;base64,__FONT__) format("truetype")}
:root{--bg:#F6F3EC;--card:#fff;--line:#E6E0D3;--t:#1C1B18;--m:#6E6A61;--p:#0F6B53;--onp:#fff;--pc:#D5EEE3;--onpc:#06372A;
 --gold:#B8892E;--goldsoft:#F3E6C8;--sv:#EFEADF;--h1:#127A5F;--h2:#0A4A3A}
html[data-theme=dark]{--bg:#0D1110;--card:#151A18;--line:#26302C;--t:#ECEAE4;--m:#97A19C;--p:#74D6B1;--onp:#00382A;--pc:#143D31;--onpc:#C8F2E0;
 --gold:#E3BD62;--goldsoft:#3A2F16;--sv:#1E2522;--h1:#145A47;--h2:#0B2F26}
@media (prefers-color-scheme:dark){html[data-theme=system]{--bg:#0D1110;--card:#151A18;--line:#26302C;--t:#ECEAE4;--m:#97A19C;--p:#74D6B1;--onp:#00382A;--pc:#143D31;--onpc:#C8F2E0;
 --gold:#E3BD62;--goldsoft:#3A2F16;--sv:#1E2522;--h1:#145A47;--h2:#0B2F26}}
*{box-sizing:border-box}
body{font-family:"Segoe UI Variable","Segoe UI",Tahoma,sans-serif;margin:0;background:var(--bg);color:var(--t);transition:background .2s}
main{padding:22px 26px 90px;max-width:820px;margin:auto;animation:in .25s ease}
@keyframes in{from{opacity:0;transform:translateX(-8px)}to{opacity:1;transform:none}}
.q{font-family:"Amiri Quran","Traditional Arabic",serif;font-size:24px;line-height:2}
.head{display:flex;align-items:center;gap:12px;margin-bottom:16px}
.head h1{margin:0;font-size:30px}.head .sp{flex:1}
.ibtn{width:42px;height:42px;border-radius:50%;border:0;background:var(--sv);color:var(--t);font-size:18px;cursor:pointer;display:grid;place-items:center}
.ibtn:hover{filter:brightness(.95)}
.muted{color:var(--m);font-size:13px}
.hero{background:linear-gradient(135deg,var(--h1),var(--h2));color:#fff;border-radius:28px;padding:24px;margin-bottom:22px;cursor:pointer}
.hero .top{display:flex;align-items:center;gap:8px;font-size:13px;opacity:.88}
.dot{width:8px;height:8px;border-radius:50%;background:var(--gold);display:inline-block}
.hero .q{font-size:27px;margin:12px 0 8px}
.hero .bot{display:flex;align-items:center}.hero .bot b{color:var(--gold);flex:1;font-size:14px}
.ghost{background:rgba(255,255,255,.12);color:#fff;border:0;border-radius:99px;padding:7px 14px;font:inherit;cursor:pointer}
h2{font-size:19px;margin:6px 4px 12px;display:flex;align-items:center;gap:10px}
.card{background:var(--card);border:1px solid var(--line);border-radius:24px;padding:14px 20px 16px;margin-bottom:12px;transition:transform .12s,box-shadow .12s}
.card.hit{cursor:pointer}.card.hit:hover{transform:translateY(-1px);box-shadow:0 6px 18px rgba(0,0,0,.06)}
.row{display:flex;align-items:center;gap:8px;flex-wrap:wrap}
.pill{border-radius:99px;padding:3px 11px;font-size:12px;font-weight:600;background:var(--pc);color:var(--onpc)}
.pill.gold{background:var(--goldsoft);color:var(--gold)}.pill.grey{background:var(--sv);color:var(--m)}
.x{margin-inline-start:auto;border:0;background:none;color:var(--m);font-size:16px;cursor:pointer;width:32px;height:32px;border-radius:50%}
.x:hover{background:var(--sv)}
.fab{position:fixed;bottom:24px;left:28px;background:var(--p);color:var(--onp);border:0;border-radius:18px;padding:15px 22px;font:600 15px inherit;font-family:inherit;cursor:pointer;box-shadow:0 8px 22px rgba(0,0,0,.18)}
.search{display:flex;align-items:center;gap:10px;background:var(--sv);border-radius:99px;padding:4px 18px;margin-bottom:16px}
.search input{flex:1;border:0;background:none;font:inherit;font-size:15px;padding:10px 0;color:var(--t);outline:none}
.sur{display:flex;align-items:center;gap:14px;background:var(--card);border-radius:18px;padding:12px 14px;margin-bottom:8px;cursor:pointer}
.sur:hover{background:var(--sv)}.sur .n{width:40px;height:40px;border-radius:12px;background:var(--pc);color:var(--onpc);display:grid;place-items:center;font-weight:700}
.sur .nm{flex:1}.sur .nm b{display:block;font-size:16px}
.lbl{color:var(--p);font-size:13px;font-weight:600;margin:14px 4px 8px}
.w{display:inline-block;padding:1px 7px;margin:2px;border-radius:10px;cursor:pointer}.w:hover{background:var(--sv)}.w.mk{cursor:default;opacity:.55;padding:1px 2px}.w.mk:hover{background:none}
.w.on{background:var(--pc);color:var(--onpc)}
.mock{background:var(--sv);border-radius:22px;padding:16px;display:flex;gap:12px}
.mock .ic{width:32px;height:32px;border-radius:50%;background:var(--p);flex:none}
.btn{background:var(--p);color:var(--onp);border:0;border-radius:99px;padding:13px 22px;font:inherit;font-weight:600;cursor:pointer}
.btn.out{background:none;color:var(--p);border:1px solid var(--line)}
.btn.tonal{background:var(--pc);color:var(--onpc)}
.seg{display:flex;background:var(--sv);border-radius:99px;padding:4px;gap:4px}
.seg button{flex:1;border:0;background:none;border-radius:99px;padding:9px;font:inherit;color:var(--t);cursor:pointer}
.seg button.on{background:var(--card);color:var(--p);font-weight:700;box-shadow:0 1px 4px rgba(0,0,0,.08)}
.chips{display:flex;gap:8px;flex-wrap:wrap}
.chip{border:1px solid var(--line);background:none;border-radius:99px;padding:7px 14px;font:inherit;color:var(--t);cursor:pointer}
.chip.on{background:var(--p);color:var(--onp);border-color:var(--p)}
.tile{flex:1;border:1px solid var(--line);border-radius:18px;padding:8px 14px}
.tile input{border:0;background:none;font:600 20px inherit;font-family:inherit;color:var(--t);width:100%;outline:none}
.switch{position:relative;width:52px;height:30px;flex:none}.switch input{display:none}
.switch span{position:absolute;inset:0;background:var(--line);border-radius:99px;transition:.2s;cursor:pointer}
.switch span:before{content:"";position:absolute;width:22px;height:22px;top:4px;right:4px;background:#fff;border-radius:50%;transition:.2s}
.switch input:checked+span{background:var(--p)}.switch input:checked+span:before{transform:translateX(-22px)}
.next{background:var(--sv);border-radius:14px;padding:12px;display:flex;align-items:center;gap:10px;margin-top:14px;font-size:14px}
.sec{background:var(--card);border:1px solid var(--line);border-radius:24px;padding:18px 20px;margin-bottom:14px}
.sec h3{margin:0 0 14px;font-size:16px}
.toast{position:fixed;bottom:24px;right:50%;transform:translateX(50%);background:var(--t);color:var(--bg);padding:10px 18px;border-radius:12px;font-size:14px;display:flex;gap:14px;align-items:center}
.toast button{background:none;border:0;color:var(--gold);font:inherit;font-weight:700;cursor:pointer}
</style></head><body>
<main id="m"></main>
<script>
const $=s=>document.querySelector(s), api=()=>pywebview.api;
let INIT, VS=[], hero=null;
const esc=s=>String(s).replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));
const ayat=n=>n==1?'آية واحدة':n==2?'آيتين':n<=10?n+' آيات':n+' آية';
function fmt12(hm){let[h,m]=hm.split(':').map(Number);return `${h%12||12}:${String(m).padStart(2,'0')} ${h<12?'ص':'م'}`}
function theme(t){document.documentElement.dataset.theme=t}
async function home(){VS=await api().verses(); const nx=await api().next_fire();
  if(!hero||!VS.find(v=>v.id==hero))hero=VS[0]?.id;
  const h=VS.find(v=>v.id==hero);
  $('#m').innerHTML=`<div class="head"><div><h1>رسايل</h1><div style="color:var(--gold);font-size:15px;font-weight:500">لعلّها رسالة ليك</div></div><span class="sp"></span>
   <button class="ibtn" title="الإعدادات" onclick="settings()">⚙</button></div>
  <div class="card" style="display:flex;align-items:center;gap:12px;background:${nx?'var(--pc)':'var(--sv)'};border:0;padding:16px 20px">
   <div style="flex:1"><b style="font-size:16px">${nx?'الرسايل شغّالة':'الرسايل موقوفة'}</b><div class="muted">${nx?'الجاية '+esc(nx):'مفيش أي رسايل لحد ما تشغّلها تاني'}</div></div>
   <label class="switch"><input type="checkbox" ${nx?'checked':''} onchange="activate(this.checked)"><span></span></label></div>
  ${h?`<div class="hero" onclick="openV('${h.id}')"><div class="top"><span class="dot"></span>${nx?'الرسالة الجاية '+esc(nx):'الرسايل موقوفة'}</div>
   <div class="q">${esc(h.text)}</div><div class="bot"><b>${esc(h.label)}</b><button class="ghost" onclick="event.stopPropagation();shuffle()">↻ آية تانية</button></div></div>`:''}
  <h2>آياتي <span class="muted" style="font-weight:400">${ayat(VS.length)}</span> ${VS.some(v=>v.new)?'<span class="pill gold">فيه آيات جديدة</span>':''}</h2>
  ${VS.length?VS.map(v=>`<div class="card hit" onclick="openV('${v.id}')"><div class="row"><span class="pill">${esc(v.label)}</span>${v.id.includes('#')?'<span class="pill grey">جزء</span>':''}${v.new?'<span class="pill gold">جديد</span>':''}
   <button class="x" title="شيل" onclick="event.stopPropagation();rm('${v.id}')">✕</button></div><div class="q">${esc(v.text)}</div></div>`).join('')
   :'<div class="card muted">مفيش آيات شغالة. دوس «أضف آية»، أو رجّع الافتراضي من الإعدادات.</div>'}
  <button class="fab" onclick="add()">＋ أضف آية</button>`}
async function activate(on){await api().set_active(on);INIT.settings.active=on;home()}
function shuffle(){const o=VS.filter(v=>v.id!=hero);if(o.length)hero=o[Math.floor(Math.random()*o.length)].id;home()}
let tt;function toast(msg,undo){document.querySelector('.toast')?.remove();const d=document.createElement('div');d.className='toast';
  d.innerHTML=`<span>${msg}</span>${undo?'<button>تراجع</button>':''}`;document.body.append(d);
  if(undo)d.querySelector('button').onclick=async()=>{d.remove();await api().add(undo);home()};clearTimeout(tt);tt=setTimeout(()=>d.remove(),5000)}
async function rm(id){await api().remove(id);await home();toast('اتشالت الآية',id)}
async function openV(id){const f=await api().focus(id);showFocus(f)}
function showFocus(f){$('#m').innerHTML=`<div class="head"><button class="ibtn" onclick="home()">→</button></div>
  <div style="text-align:center;padding:10px 20px"><div style="color:var(--gold);font-size:20px">✦</div><p><span class="pill">${esc(f.label)}</span></p>
  <div class="q" style="font-size:30px">${f.from?f.words.map((w,i)=>w==='\u06DE'?'':`<span style="color:${i+1>=f.from&&i+1<=f.to?'var(--p)':'var(--m)'}">${esc(w)}</span>`).join(' '):esc(f.text)}</div>
  ${f.from?'<p class="muted">الجزء الملوّن هو اللي اخترته، ومعروض في سياق الآية كاملة.</p>':''}</div>`}
function add(){
  $('#m').innerHTML=`<div class="head"><button class="ibtn" onclick="home()">→</button><h1 style="font-size:22px">أضف آية</h1></div>
   <div class="search">🔍<input id="q" placeholder="ابحث بكلمة من الآية أو اسم السورة" autofocus></div><div id="res"></div>`;
  const draw=async()=>{const t=$('#q').value.trim();const r=t?await api().search(t):[];
    const ss=INIT.surahs.filter(s=>!t||s.name.includes(t)||String(s.n)==t);
    $('#res').innerHTML=(r.length?`<div class="lbl">آيات فيها «${esc(t)}»</div>`+r.map(h=>`<div class="card hit" onclick="pick(${h.s},${h.a})"><span class="pill">${esc(h.label)}</span><div class="q" style="font-size:20px">${esc(h.text)}</div></div>`).join(''):'')
     +(t&&!r.length&&!ss.length?'<p class="muted">مفيش نتايج. جرّب كلمة تانية.</p>':'')
     +(ss.length?`<div class="lbl">${t?'سور':'أو اختار من السور'}</div>`+ss.map(s=>`<div class="sur" onclick="surah(${s.n})"><span class="n">${s.n}</span><span class="nm"><b>${s.name}</b><span class="muted">${ayat(s.ayat)}</span></span><span class="muted">‹</span></div>`).join(''):'')};
  let tm;$('#q').oninput=()=>{clearTimeout(tm);tm=setTimeout(draw,220)};draw()}
async function surah(n){const ay=await api().surah(n);const s=INIT.surahs[n-1];
  $('#m').innerHTML=`<div class="head"><button class="ibtn" onclick="add()">→</button><h1 style="font-size:22px">سورة ${s.name}</h1></div><p class="muted">اختار الآية اللي عايزها</p>`+
   ay.map((t,i)=>`<div class="card hit" onclick="pick(${n},${i+1})"><span class="pill">آية ${i+1}</span><div class="q" style="font-size:20px">${esc(t)}</div></div>`).join('')}
let P;function pick(s,a){P={s,a,end:a,wf:null,wt:null};render()}
async function render(){const p=await api().preview(P.s,P.a,P.end,P.wf,P.wt);
  const lo=P.wf?Math.min(P.wf,P.wt||P.wf):0,hi=P.wf?Math.max(P.wf,P.wt||P.wf):0;
  $('#m').innerHTML=`<div class="head"><button class="ibtn" onclick="add()">→</button><h1 style="font-size:22px">اختار اللي يوصلك</h1></div>
   <div class="sec"><span class="pill">${esc(INIT.surahs[P.s-1].name)} · ${P.a}</span><p class="muted">ⓘ عايز جزء بس؟ دوس على أول كلمة وبعدين آخر كلمة.</p>
   <div class="q">${p.words.map((w,i)=>w==='\u06DE'?'':p.marks[i]?`<span class="w mk ${i+1>=lo&&i+1<=hi?'on':''}">${esc(w)}</span>`:`<span class="w ${i+1>=lo&&i+1<=hi?'on':''}" onclick="word(${i+1})">${esc(w)}</span>`).join('')}</div>
   ${P.wf?'<button class="btn out" onclick="P.wf=P.wt=null;render()">ارجع للآية كاملة</button>':
    (P.a<p.max?`<div class="row" style="margin-top:10px"><div style="flex:1"><b>كمّل لحد آية ${P.end}</b><div class="muted">لو المعنى محتاج الآيات اللي بعدها</div></div>
      <button class="ibtn" onclick="P.end=Math.max(P.a,P.end-1);render()">−</button><button class="ibtn" onclick="P.end=Math.min(${p.max},P.a+5,P.end+1);render()">+</button></div>`:'')}</div>
   <h2>كده هتوصلك</h2><div class="mock"><span class="ic"></span><div><div class="muted"><b>رسايل · ${esc(p.label)}</b></div><div class="q" style="font-size:20px">${esc(p.text)}</div></div></div>
   <p><button class="btn" style="width:100%;padding:15px" onclick="doAdd('${p.id}')">✓ أضف للآيات</button></p>`}
function word(n){P.end=P.a;if(!P.wf||P.wt){P.wf=n;P.wt=null}else P.wt=n;render()}
async function doAdd(id){await api().add(id);home();toast('اتضافت ✓')}
async function settings(){const s=INIT.settings;const nx=await api().next_fire();
  const seg=(name,opts,cur)=>`<div class="seg">${opts.map(([k,l])=>`<button class="${cur==k?'on':''}" onclick="setv('${name}','${k}')">${l}</button>`).join('')}</div>`;
  const tile=(lab,key)=>`<label class="tile"><div class="muted">${lab}</div><input type="time" value="${s[key]}" onchange="setv('${key}',this.value)"></label>`;
  let body='';
  if(s.mode=='interval')body=`<div class="muted" style="margin-bottom:8px">كل قد إيه؟</div><div class="chips">${[[5,'5 دقايق'],[10,'10 دقايق'],[15,'ربع ساعة'],[30,'نص ساعة'],[60,'ساعة'],[120,'ساعتين'],[180,'3 ساعات'],[240,'4 ساعات'],[360,'6 ساعات'],[720,'12 ساعة']]
     .map(([m,l])=>`<button class="chip ${s.interval_minutes==m?'on':''}" onclick="setv('interval_minutes',${m})">${l}</button>`).join('')}</div>
    <div class="row" style="margin-top:16px"><div style="flex:1"><b>ساعات هدوء</b><div class="muted">مفيش رسايل في الوقت ده</div></div>
     <label class="switch"><input type="checkbox" ${s.quiet_enabled?'checked':''} onchange="setv('quiet_enabled',this.checked)"><span></span></label></div>
    ${s.quiet_enabled?`<div class="row" style="margin-top:10px">${tile('من','quiet_start')}${tile('لحد','quiet_end')}</div>`:''}`;
  else if(s.mode=='fixed')body=`<div class="muted" style="margin-bottom:8px">كل يوم في المواعيد دي</div><div class="chips">${[...s.fixed_times].sort().map(t=>`<span class="chip on">${fmt12(t)} <a style="cursor:pointer" onclick="delT('${t}')">✕</a></span>`).join('')}
     <label class="chip">＋ موعد <input type="time" style="border:0;background:none;color:inherit;font:inherit" onchange="addT(this.value)"></label></div>`;
  else body=`<div class="muted" style="margin-bottom:8px">هتوصلك في أوقات مختلفة كل يوم، جوه الوقت ده</div><div class="row">${tile('من','random_start')}${tile('لحد','random_end')}</div>
    <div class="row" style="margin-top:14px"><b style="flex:1">كام مرة في اليوم</b><b id="rcv" style="color:var(--p);font-size:20px">${Math.min(s.random_count,maxRC())}</b></div>
    <input type="range" min="1" max="${maxRC()}" value="${Math.min(s.random_count,maxRC())}" style="width:100%;accent-color:var(--p)" oninput="$('#rcv').textContent=this.value" onchange="setv('random_count',+this.value)">
    <div class="muted">أقصى عدد ${maxRC()}: رسالة كل ربع ساعة من الوقت اللي اخترته.</div>`;
  $('#m').innerHTML=`<div class="head"><button class="ibtn" onclick="home()">→</button><h1 style="font-size:22px">الإعدادات</h1></div>
  <div class="sec"><h3>الرسايل توصل إمتى؟</h3>${seg('mode',[['interval','كل فترة'],['fixed','مواعيد'],['random','عشوائي']],s.mode)}<div style="margin-top:16px">${body}</div>
   <div class="next"><span class="dot"></span>${nx?'الرسالة الجاية: '+esc(nx):'الرسايل موقوفة من الصفحة الرئيسية'}</div></div>
  <div class="sec"><h3>المظهر</h3>${seg('theme',[['system','تلقائي'],['light','فاتح'],['dark','غامق']],s.theme)}</div>
  <div class="sec"><h3>أدوات</h3><div class="row"><label class="switch"><input type="checkbox" ${INIT.startup?'checked':''} onchange="startup(this.checked)"><span></span></label> تشغيل مع الويندوز</div>
   <p><button class="btn tonal" onclick="restore()">↻ رجّع الآيات الافتراضية</button> <span class="muted">الآيات اللي إنت ضفتها هتفضل زي ما هي.</span></p></div>
  <p class="muted">نص القرآن من مشروع تنزيل (tanzil.net) بدون تعديل في حروفه، والبسملة اللي في أول كل سورة مش بتظهر كجزء من أول آية · خط أميري قرآن.</p>`}
async function setv(k,v){INIT.settings[k]=v;if(k=='theme')theme(v);try{await api().save_settings(INIT.settings)}catch(e){toast('فيه وقت مش مظبوط');INIT.settings=(await api().init()).settings;theme(INIT.settings.theme||'system')}settings()}
function maxRC(){const s=INIT.settings,m=x=>{const[h,mm]=x.split(':').map(Number);return h*60+mm};let w=m(s.random_end)-m(s.random_start);if(w<=0)w+=1440;return Math.max(1,Math.floor(w/15))}
function addT(t){if(t&&!INIT.settings.fixed_times.includes(t))setv('fixed_times',[...INIT.settings.fixed_times,t])}
function delT(t){if(INIT.settings.fixed_times.length>1)setv('fixed_times',INIT.settings.fixed_times.filter(x=>x!=t))}
async function startup(on){INIT.startup=await api().set_startup(on)}
async function restore(){await api().restore();home();toast('رجعت الآيات الافتراضية')}
window.addEventListener('pywebviewready',async()=>{INIT=await api().init();theme(INIT.settings.theme||'system');
  if(INIT.focus)showFocus(INIT.focus);else home()});
</script></body></html>"""


def _html() -> str:
    import base64
    font = (data_dir() / "fonts" / "amiri_quran.ttf").read_bytes()
    return HTML.replace("__FONT__", base64.b64encode(font).decode())


def run(focus: str | None) -> None:
    api = Api(focus)
    webview.create_window("رسايل", html=_html(), js_api=api, width=820, height=700, min_size=(520, 480))
    webview.start()
