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
from rasayel.core.quran import Quran

TIME = re.compile(r"^([01]?\d|2[0-3]):[0-5]\d$")


class Api:
    def __init__(self, focus: str | None):
        self.store = Store()
        self.q = Quran(data_dir())
        self.focus = focus
        st = self.store.load()
        self.fresh = merge.new_ids(self.store.catalog, Store.user(st))
        u = Store.user(st)
        merge.mark_seen(self.store.catalog, u)
        st["user"] = u.to_dict()
        self.store.save(st)

    def _card(self, vid: str) -> dict:
        return {"id": vid, "label": self.q.label(vid), "text": self.q.text(vid), "new": vid in self.fresh}

    def init(self) -> dict:
        st = self.store.load()
        f = None
        if self.focus and self.focus.startswith("v:"):
            ref = parse(self.focus[2:])
            f = {"label": self.q.label(ref), "words": self.q.ayah(ref.surah, ref.start).split(" "),
                 "from": ref.word_from, "to": ref.word_to, "text": self.q.text(ref)}
        return {"settings": st["settings"], "surahs": self.q.surahs, "focus": f,
                "startup": _startup_enabled()}

    def verses(self) -> list[dict]:
        st = self.store.load()
        return [self._card(v) for v in merge.active_ids(self.store.catalog, Store.user(st))]

    def _edit(self, fn) -> list[dict]:
        st = self.store.load()
        u = Store.user(st)
        fn(u)
        st["user"] = u.to_dict()
        self.store.save(st)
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
        return [{"s": s, "a": a, "label": f"{self.q.surah_name(s)} · {a}", "text": self.q.ayah(s, a)}
                for s, a in self.q.search(text)]

    def surah(self, n: int) -> list[str]:
        return [self.q.ayah(n, a) for a in range(1, self.q.surahs[n - 1]["ayat"] + 1)]

    def preview(self, s: int, a: int, end: int, wf: int | None, wt: int | None) -> dict:
        ref = VerseRef(s, a, a, wf, wt) if wf else VerseRef(s, a, max(a, end))
        return {"id": ref.to_id(), "label": self.q.label(ref), "text": self.q.text(ref),
                "words": self.q.ayah(s, a).split(" "), "max": self.q.surahs[s - 1]["ayat"]}

    def save_settings(self, s: dict) -> bool:
        for k in ("quiet_start", "quiet_end", "random_start", "random_end"):
            if not TIME.match(str(s.get(k, ""))):
                raise ValueError(k)
        if s["mode"] == "fixed" and not (s["fixed_times"] and all(TIME.match(t) for t in s["fixed_times"])):
            raise ValueError("fixed_times")
        norm = lambda t: t.zfill(5)  # noqa: E731
        for k in ("quiet_start", "quiet_end", "random_start", "random_end"):
            s[k] = norm(s[k])
        s["fixed_times"] = [norm(t) for t in s["fixed_times"]]
        st = self.store.load()
        st["settings"] = {**st["settings"], **s}
        self.store.save(st)
        return True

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


HTML = r"""<!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8">
<style>
:root{--g:#1F6F54;--bg:#f6f4ef;--card:#fff;--t:#222;--m:#777}
@media (prefers-color-scheme:dark){:root{--g:#7FC8A9;--bg:#1b1c1b;--card:#262826;--t:#eee;--m:#aaa}}
body{font-family:"Segoe UI","Tahoma",sans-serif;margin:0;background:var(--bg);color:var(--t)}
nav{display:flex;gap:4px;padding:10px 12px;background:var(--g)}
nav button{background:none;border:0;color:#fff;font-size:15px;padding:8px 14px;border-radius:8px;cursor:pointer;opacity:.75}
nav button.on{background:rgba(255,255,255,.18);opacity:1}
main{padding:14px;max-width:760px;margin:auto}
.card{background:var(--card);border-radius:10px;padding:12px 14px;margin-bottom:10px;box-shadow:0 1px 3px rgba(0,0,0,.08)}
.lbl{color:var(--g);font-size:13px;font-weight:600;display:flex;align-items:center;gap:8px}
.lbl .x{margin-inline-start:auto;border:0;background:none;color:var(--m);font-size:18px;cursor:pointer}
.ay{font-size:21px;line-height:1.9;margin-top:4px}
.new{background:var(--g);color:var(--bg);border-radius:6px;padding:0 6px;font-size:11px}
input,select{font:inherit;padding:7px 9px;border:1px solid #bbb;border-radius:8px;background:var(--card);color:var(--t)}
button.p{background:var(--g);color:#fff;border:0;border-radius:8px;padding:9px 16px;font:inherit;cursor:pointer}
button.s{background:none;border:1px solid var(--g);color:var(--g);border-radius:8px;padding:8px 14px;font:inherit;cursor:pointer}
.row{display:flex;gap:10px;align-items:center;margin:8px 0;flex-wrap:wrap}
.hit{cursor:pointer}.hit:hover{outline:2px solid var(--g)}
.w{display:inline-block;padding:2px 5px;margin:2px;border-radius:6px;cursor:pointer;font-size:22px}
.w.on{background:color-mix(in srgb,var(--g) 30%,transparent)}
.hl{color:var(--g);font-weight:700}
.muted{color:var(--m);font-size:13px}
</style></head><body>
<nav><button data-t="list" class="on">آياتي</button><button data-t="add">إضافة آية</button><button data-t="set">الإعدادات</button></nav>
<main id="m"></main>
<script>
const $=s=>document.querySelector(s), api=()=>pywebview.api;
let INIT, tab='list';
const esc=s=>String(s).replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));
document.querySelectorAll('nav button').forEach(b=>b.onclick=()=>show(b.dataset.t));
function show(t){tab=t;document.querySelectorAll('nav button').forEach(b=>b.classList.toggle('on',b.dataset.t==t));({list,add,set})[t]()}
function cards(vs){ if(!vs.length) return '<p class="muted">مفيش آيات. ضيف من «إضافة آية» أو رجّع الافتراضي من الإعدادات.</p>';
  return vs.map(v=>`<div class="card"><div class="lbl">${esc(v.label)} ${v.new?'<span class="new">جديد</span>':''}<button class="x" title="شيل" onclick="rm('${v.id}')">✕</button></div><div class="ay">${esc(v.text)}</div></div>`).join('')}
async function list(){ $('#m').innerHTML=cards(await api().verses()) }
async function rm(id){ if(confirm('تشيل الآية دي؟')) $('#m').innerHTML=cards(await api().remove(id)) }
function add(){
  $('#m').innerHTML=`<div class="row"><input id="q" style="flex:1" placeholder="ابحث بكلام الآية… (مثلاً: مع العسر)">
   <select id="su"><option value="">أو اختار سورة</option>${INIT.surahs.map(s=>`<option value="${s.n}">${s.n}. ${s.name}</option>`).join('')}</select></div><div id="res"></div>`;
  let tm; $('#q').oninput=()=>{clearTimeout(tm);tm=setTimeout(async()=>{const r=await api().search($('#q').value);
    $('#res').innerHTML=r.map(h=>`<div class="card hit" onclick="pick(${h.s},${h.a})"><div class="lbl">${esc(h.label)}</div><div class="ay" style="font-size:17px">${esc(h.text)}</div></div>`).join('')},250)};
  $('#su').onchange=async()=>{const n=+$('#su').value; if(!n)return; const ay=await api().surah(n);
    $('#res').innerHTML=ay.map((t,i)=>`<div class="card hit" onclick="pick(${n},${i+1})"><div class="lbl">آية ${i+1}</div><div style="font-size:17px">${esc(t)}</div></div>`).join('')};
}
let P;
async function pick(s,a){P={s,a,end:a,wf:null,wt:null}; render()}
async function render(){const p=await api().preview(P.s,P.a,P.end,P.wf,P.wt);
  const lo=P.wf?Math.min(P.wf,P.wt||P.wf):0, hi=P.wf?Math.max(P.wf,P.wt||P.wf):0;
  $('#m').innerHTML=`<div class="card"><div class="lbl">${esc(p.label)}</div>
   <p class="muted">عايز جزء بس؟ دوس على أول كلمة وبعدين آخر كلمة.</p>
   <div>${p.words.map((w,i)=>`<span class="w ${i+1>=lo&&i+1<=hi?'on':''}" onclick="word(${i+1})">${esc(w)}</span>`).join('')}</div>
   ${P.wf?'<button class="s" onclick="P.wf=P.wt=null;render()">الآية كاملة</button>':
     (P.a<p.max?`<div class="row">لحد آية: <b>${P.end}</b> <button class="s" onclick="P.end=Math.max(P.a,P.end-1);render()">−</button><button class="s" onclick="P.end=Math.min(${p.max},P.a+5,P.end+1);render()">+</button></div>`:'')}
   <p class="muted">هيظهر في النوتفكيشن:</p><div class="ay">${esc(p.text)}</div>
   <div class="row"><button class="p" onclick="doAdd('${p.id}')">أضف</button><button class="s" onclick="add()">رجوع</button></div></div>`}
function word(n){P.end=P.a; if(!P.wf||P.wt){P.wf=n;P.wt=null}else P.wt=n; render()}
async function doAdd(id){await api().add(id); show('list')}
function set(){const s=INIT.settings;
  const t=(id,v)=>`<input id="${id}" value="${v}" size="5">`;
  $('#m').innerHTML=`<div class="card"><b>النوتفكيشن تطلع إمتى؟</b>
  ${[['interval','كل فترة ثابتة'],['fixed','مواعيد ثابتة في اليوم'],['random','عشوائي جوه وقت معين']].map(([k,l])=>`<div class="row"><label><input type="radio" name="mode" value="${k}" ${s.mode==k?'checked':''}> ${l}</label></div>`).join('')}
  <hr><div id="mi"><div class="row">كل <select id="iv">${[[30,'نص ساعة'],[60,'ساعة'],[120,'ساعتين'],[180,'3 ساعات'],[240,'4 ساعات'],[360,'6 ساعات'],[720,'12 ساعة']].map(([m,l])=>`<option value="${m}" ${s.interval_minutes==m?'selected':''}>${l}</option>`).join('')}</select></div>
   <div class="row"><label><input type="checkbox" id="qe" ${s.quiet_enabled?'checked':''}> ساعات هدوء</label> من ${t('qs',s.quiet_start)} لحد ${t('qn',s.quiet_end)}</div></div>
  <div id="mf" class="row">المواعيد: <input id="ft" style="flex:1" value="${s.fixed_times.join('، ')}"></div>
  <div id="mr"><div class="row">من ${t('rs',s.random_start)} لحد ${t('rn',s.random_end)} — كام مرة: <input id="rc" type="number" min="1" max="12" value="${s.random_count}" style="width:60px"></div></div>
  <div class="row"><button class="p" onclick="save()">احفظ</button><span id="ok" class="muted"></span></div></div>
  <div class="card"><div class="row"><label><input type="checkbox" id="st" ${INIT.startup?'checked':''}> تشغيل مع الويندوز</label></div>
  <div class="row"><button class="s" onclick="restore()">استرجاع الآيات الافتراضية</button><span class="muted">الآيات اللي إنت ضفتها هتفضل زي ما هي.</span></div>
  <p class="muted">نص القرآن من مشروع تنزيل (tanzil.net) كما هو بدون تعديل.</p></div>`;
  const vis=()=>{const m=document.querySelector('[name=mode]:checked').value;$('#mi').hidden=m!='interval';$('#mf').hidden=m!='fixed';$('#mr').hidden=m!='random'};
  document.querySelectorAll('[name=mode]').forEach(r=>r.onchange=vis);vis();
  $('#st').onchange=async()=>{INIT.startup=await api().set_startup($('#st').checked)};
}
async function save(){const s={mode:document.querySelector('[name=mode]:checked').value,interval_minutes:+$('#iv').value,
  quiet_enabled:$('#qe').checked,quiet_start:$('#qs').value.trim(),quiet_end:$('#qn').value.trim(),
  fixed_times:$('#ft').value.split(/[،,\s]+/).filter(Boolean),random_start:$('#rs').value.trim(),random_end:$('#rn').value.trim(),
  random_count:Math.max(1,Math.min(12,+$('#rc').value||3))};
  try{await api().save_settings(s);INIT.settings={...INIT.settings,...s};$('#ok').textContent='اتحفظ ✓'}catch(e){$('#ok').textContent='فيه وقت مكتوب غلط (اكتبه كده: 23:00)'}}
async function restore(){await api().restore(); show('list')}
window.addEventListener('pywebviewready',async()=>{INIT=await api().init();
  if(INIT.focus){const f=INIT.focus;$('#m').innerHTML=`<div class="card"><div class="lbl">${esc(f.label)}</div><div class="ay">${
    f.from?f.words.map((w,i)=>i+1>=f.from&&i+1<=f.to?`<span class="hl">${esc(w)}</span>`:esc(w)).join(' '):esc(f.text)}</div></div>`}
  else show('list')});
</script></body></html>"""


def run(focus: str | None) -> None:
    api = Api(focus)
    webview.create_window("رسايل", html=HTML, js_api=api, width=820, height=700, min_size=(520, 480))
    webview.start()
