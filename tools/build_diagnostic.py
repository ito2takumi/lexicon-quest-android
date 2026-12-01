"""Generate a single diagnostic HTML page (SPEC 6.3) from the vocab JSON.

Usage:
    python tools/build_diagnostic.py      # write build/diagnostic/diagnostic.html

The output is one file that works without external files or network access. Open it in a browser to take the test.
Generated files go in build/ (not committed). Uses only the standard library.
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

import build_vocab

ROOT = Path(__file__).resolve().parent.parent
WORDS = ROOT / "app" / "src" / "main" / "assets" / "vocab_words.json"
OUT = ROOT / "build" / "diagnostic" / "diagnostic.html"


def pool_data() -> dict:
    words = json.loads(WORDS.read_text(encoding="utf-8"))["words"]
    pool = [
        {"id": w["id"], "w": w["headword"], "d": w["definition"], "dom": w["domain"],
         "lv": w["difficulty"], "pos": w["pos"], "ipa": w.get("ipa") or ""}
        for w in words if w.get("inDiagnosticPool")
    ]
    domains = [{"id": i, "name": n} for i, n in zip(build_vocab.DOMAIN_IDS, build_vocab.DOMAIN_NAMES)]
    return {"domains": domains, "pool": pool}


def render(data: dict) -> str:
    payload = json.dumps(data, ensure_ascii=False, separators=(",", ":")).replace("</", "<\\/")
    return TEMPLATE.replace("/*__DATA__*/null", payload)


def main() -> int:
    sys.stdout.reconfigure(encoding="utf-8")
    data = pool_data()
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(render(data), encoding="utf-8", newline="\n")
    print(f"wrote {OUT.relative_to(ROOT).as_posix()} (pool {len(data['pool'])} words)")
    return 0


TEMPLATE = r"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Lexicon Quest Diagnostic</title>
<style>
:root { --bg:#fff; --fg:#3c3c3c; --mut:#777; --card:#fff; --bd:#e5e5e5; --g:#58cc02; --gd:#58a700;
  --b:#1cb0f6; --bdk:#1899d6; --r:#ff4b4b; --y:#ffc800; --sel:#ddf4ff; }
@media (prefers-color-scheme: dark) { :root { --bg:#131f24; --fg:#f1f7fb; --mut:#9aa5ab; --card:#202f36; --bd:#37464f; --sel:#173b4f; } }
* { box-sizing: border-box; }
body { margin:0; background:var(--bg); color:var(--fg); font:16px/1.5 system-ui, -apple-system, "Segoe UI", sans-serif; }
main { max-width:680px; margin:0 auto; padding:16px; }
h1 { font-size:22px; margin:8px 0; } h2 { font-size:18px; margin:20px 0 8px; }
.mut { color:var(--mut); font-size:14px; }
.bar { height:14px; background:var(--bd); border-radius:7px; overflow:hidden; margin:8px 0 16px; }
.bar i { display:block; height:100%; background:var(--g); }
.word { font-size:34px; font-weight:800; text-align:center; margin:18px 0 2px; }
.ipa { text-align:center; color:var(--mut); margin-bottom:16px; }
button { font:inherit; cursor:pointer; }
.opt { display:block; width:100%; text-align:left; padding:12px 14px; margin:8px 0; background:var(--card); color:var(--fg);
  border:2px solid var(--bd); border-bottom-width:4px; border-radius:14px; }
.opt:hover { background:var(--sel); border-color:var(--b); }
.go { display:block; width:100%; padding:13px; margin:10px 0; border:0; border-radius:14px; color:#fff; font-weight:800;
  letter-spacing:.5px; text-transform:uppercase; background:var(--g); box-shadow:0 4px 0 var(--gd); }
.go.blue { background:var(--b); box-shadow:0 4px 0 var(--bdk); }
.go.ghost { background:transparent; color:var(--mut); box-shadow:none; border:2px solid var(--bd); }
.row { display:flex; gap:8px; align-items:center; margin:4px 0; font-size:14px; }
.row .n { width:190px; flex:none; } .row .b { flex:1; height:12px; background:var(--bd); border-radius:6px; overflow:hidden; }
.row .b i { display:block; height:100%; } .row .s { width:88px; text-align:right; flex:none; }
.weak { background:var(--r); } .normal { background:var(--y); } .strong { background:var(--g); }
.tag { font-size:12px; padding:1px 7px; border-radius:8px; color:#fff; }
textarea { width:100%; height:110px; font:12px/1.4 ui-monospace, monospace; background:var(--card); color:var(--fg);
  border:2px solid var(--bd); border-radius:10px; padding:8px; }
details { margin:10px 0; } summary { cursor:pointer; font-weight:700; }
.miss { border-bottom:1px solid var(--bd); padding:8px 0; font-size:14px; }
@media (max-width:520px) { .row .n { width:120px; } }
</style>
</head>
<body><main id="app"></main>
<script>
"use strict";
const DATA = /*__DATA__*/null;
const KEY = "lexicon-quest-diagnostic-v2";
const STAGE1_PER_DOMAIN = { 1: 3, 2: 3, 3: 2 };   // 8 per domain (easy 3, medium 3, hard 2)
const NORMAL_STAGE2 = { 1: 3, 2: 3, 3: 2 };       // 8 for "normal" domains
const N_WEAK = 8, N_STRONG = 8;                   // bottom 8 = weak, top 8 = strong, the rest = normal

const byId = new Map(DATA.pool.map(w => [w.id, w]));
const domOrder = new Map(DATA.domains.map((d, i) => [d.id, i]));
const domName = new Map(DATA.domains.map(d => [d.id, d.name]));
const $ = document.getElementById("app");

function shuffle(a) { a = a.slice(); for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; }
function esc(s) { return String(s).replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c])); }

// Pick words by difficulty as specified (short difficulties are filled from the others)
function pickByDifficulty(words, quota) {
  const rest = shuffle(words), out = [];
  for (const [lv, n] of Object.entries(quota)) {
    for (const w of rest.filter(w => w.lv === +lv).slice(0, n)) out.push(w);
  }
  const want = Object.values(quota).reduce((a, b) => a + b, 0);
  for (const w of rest) { if (out.length >= want) break; if (!out.includes(w)) out.push(w); }
  return out;
}

function poolOf(dom) { return DATA.pool.filter(w => w.dom === dom); }

function stage1Queue() {
  return shuffle(DATA.domains.flatMap(d => pickByDifficulty(poolOf(d.id), STAGE1_PER_DOMAIN)).map(w => w.id));
}

// Distractors: same domain and same pos first, then same pos in other domains, then anything
function options(w) {
  const others = DATA.pool.filter(x => x.id !== w.id && x.d !== w.d);
  const tiers = [
    others.filter(x => x.dom === w.dom && x.pos === w.pos),
    others.filter(x => x.dom !== w.dom && x.pos === w.pos),
    others,
  ];
  const picked = [];
  for (const t of tiers) for (const x of shuffle(t)) {
    if (picked.length >= 3) break;
    if (!picked.some(p => p.d === x.d)) picked.push(x);
  }
  return shuffle([w, ...picked]).map(x => x.id);
}

function stageStats(st, stage) {
  const per = new Map(DATA.domains.map(d => [d.id, { c: 0, u: 0, n: 0 }]));
  for (const [id, s, a] of st.answers) {
    if (stage && s !== stage) continue;
    const p = per.get(byId.get(id).dom); p.n++;
    if (a === "c") p.c++; else if (a === "u") p.u++;
  }
  return per;
}

// Strengths (relative): rank by stage-1 correct count; ties go lower with more "don't know", then by domain order
function rankDomains(st) {
  const per = stageStats(st, 1);
  return DATA.domains.map(d => d.id).sort((a, b) =>
    per.get(a).c - per.get(b).c || per.get(b).u - per.get(a).u || domOrder.get(a) - domOrder.get(b));
}
function domainLevels(st) {
  const ranked = rankDomains(st), lv = {};
  ranked.forEach((id, i) => { lv[id] = i < N_WEAK ? "weak" : i >= ranked.length - N_STRONG ? "strong" : "normal"; });
  return lv;
}

function stage2Queue(st) {
  const asked = new Set(st.answers.map(a => a[0]));
  const lv = st.domainLevels, out = [];
  for (const dom of rankDomains(st)) {
    const rest = poolOf(dom).filter(w => !asked.has(w.id));
    let take = [];
    if (lv[dom] === "weak") take = rest;
    else if (lv[dom] === "normal") take = pickByDifficulty(rest, NORMAL_STAGE2);
    take = shuffle(take).sort((a, b) => a.lv - b.lv);  // easy -> hard within a domain
    out.push(...take.map(w => w.id));
  }
  return out;
}

// ---- Saving (resume after closing the browser) ----
function save(st) { try { localStorage.setItem(KEY, JSON.stringify(st)); } catch (e) {} }
function load() { try { return JSON.parse(localStorage.getItem(KEY)); } catch (e) { return null; } }
function newSession() {
  const rnd = new Uint8Array(8); crypto.getRandomValues(rnd);
  return { sessionId: Array.from(rnd, b => b.toString(16).padStart(2, "0")).join(""),
           takenAt: new Date().toISOString(), stage: 1, queue: stage1Queue(), idx: 0, answers: [],
           opts: null, domainLevels: {}, view: "question", finished: false };
}

// ---- Result string (LQD2.) ----
function resultString(st) {
  const obj = { v: 2, sessionId: st.sessionId, takenAt: st.takenAt, finished: st.finished,
                domainLevels: st.domainLevels, answers: st.answers };
  const bytes = new TextEncoder().encode(JSON.stringify(obj));
  let bin = ""; for (let i = 0; i < bytes.length; i += 0x8000) bin += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
  return "LQD2." + btoa(bin);
}

// ---- Screens ----
let S = load();

function draw() {
  if (!S) return drawStart();
  if (S.view === "question") return drawQuestion();
  return drawResult();
}

function drawStart() {
  $.innerHTML = `<h1>Lexicon Quest · Diagnostic</h1>
  <p>Stage 1 asks 200 questions (8 from each of ${DATA.domains.length} fields). Your stronger and weaker fields are then
  worked out, and Stage 2 continues with your weaker fields first. You can stop at any time and still get a result.</p>
  <p class="mut">Pool: ${DATA.pool.length} words. Progress is saved in this browser, so you can close the page and come back.</p>
  <button class="go" onclick="start()">Start</button>`;
}
function start() { S = newSession(); save(S); draw(); }

function drawQuestion() {
  if (S.idx >= S.queue.length) return endStage();
  const id = S.queue[S.idx], w = byId.get(id);
  if (!S.opts || S.opts.for !== id) { S.opts = { for: id, ids: options(w) }; save(S); }
  const total = S.queue.length;
  $.innerHTML = `<div class="mut">Stage ${S.stage} · ${S.idx + 1} / ${total}${S.stage === 2 ? " · " + esc(domName.get(w.dom)) : ""}</div>
  <div class="bar"><i style="width:${S.idx / total * 100}%"></i></div>
  <div class="word">${esc(w.w)}</div><div class="ipa">${w.ipa ? "/" + esc(w.ipa) + "/" : ""}</div>
  ${S.opts.ids.map(o => `<button class="opt" onclick="answer('${o}')">${esc(byId.get(o).d)}</button>`).join("")}
  <button class="opt" onclick="answer('u')"><b>I don't know</b></button>
  <button class="go ghost" onclick="stopHere()">Stop here and get my result</button>`;
}

function answer(o) {
  const id = S.queue[S.idx];
  S.answers.push([id, S.stage, o === "u" ? "u" : o === id ? "c" : o]);
  S.idx++; S.opts = null; save(S); draw();
}

function endStage() {
  if (S.stage === 1) { S.domainLevels = domainLevels(S); S.view = "stage1done"; }
  else { S.finished = true; S.view = "done"; }
  save(S); draw();
}
function stopHere() {
  if (!confirm("Stop here? You will get a result with the answers so far.")) return;
  if (S.stage === 1 && S.idx >= S.queue.length) S.domainLevels = domainLevels(S);
  S.view = "done"; save(S); draw();
}
function startStage2() {
  S.stage = 2; S.queue = stage2Queue(S); S.idx = 0; S.opts = null; S.view = "question"; save(S); draw();
}
function restart() {
  if (!confirm("Start a new diagnostic? The current one will be discarded (copy your result first).")) return;
  try { localStorage.removeItem(KEY); } catch (e) {}
  S = null; draw();
}

function drawResult() {
  const all = stageStats(S, 0), s1 = stageStats(S, 1);
  const total = S.answers.length, correct = S.answers.filter(a => a[2] === "c").length;
  const lv = S.domainLevels, hasLv = Object.keys(lv).length > 0;
  const order = hasLv ? rankDomains(S) : DATA.domains.map(d => d.id);
  const rows = order.map(id => {
    const p = all.get(id), q = s1.get(id), cls = hasLv ? lv[id] : "normal";
    const pct = p.n ? Math.round(p.c / p.n * 100) : 0;
    return `<div class="row"><span class="n">${esc(domName.get(id))}${hasLv ? ` <span class="tag ${cls}">${cls}</span>` : ""}</span>
      <span class="b"><i class="${cls}" style="width:${pct}%"></i></span><span class="s">${p.c}/${p.n} (S1 ${q.c}/${q.n})</span></div>`;
  }).join("");
  const misses = S.answers.filter(a => a[2] !== "c").map(([id, st, a]) => {
    const w = byId.get(id), chosen = a === "u" ? "I don't know" : byId.get(a).d;
    return `<div class="miss"><b>${esc(w.w)}</b> <span class="mut">${w.ipa ? "/" + esc(w.ipa) + "/" : ""}</span><br>
      ✓ ${esc(w.d)}<br><span class="mut">${a === "u" ? "?" : "✗"} ${esc(chosen)}</span></div>`;
  }).join("");
  const stage1Done = S.view === "stage1done";
  $.innerHTML = `<h1>${stage1Done ? "Stage 1 complete" : S.finished ? "Diagnostic complete" : "Diagnostic stopped"}</h1>
  <p><b>${correct} / ${total}</b> correct${hasLv ? "" : " · strengths are worked out after Stage 1"}</p>
  <h2>By field</h2>${rows}
  <h2>Result for the app</h2>
  <p class="mut">Copy this text and paste it into Vocabulary Lab → "Import diagnostic result".</p>
  <textarea id="res" readonly>${resultString(S)}</textarea>
  <button class="go blue" id="cp" onclick="copyResult()">Copy result</button>
  ${stage1Done ? `<button class="go" onclick="startStage2()">Continue to Stage 2 (${stage2Queue(S).length} questions)</button>
     <button class="go ghost" onclick="S.view='done';save(S);draw()">Finish without Stage 2</button>` : ""}
  <details><summary>Review mistakes and "I don't know" (${total - correct})</summary>${misses}</details>
  <button class="go ghost" onclick="restart()">Start a new diagnostic</button>`;
}

function copyResult() {
  const t = document.getElementById("res"); t.select();
  const done = () => { document.getElementById("cp").textContent = "Copied ✓"; };
  if (navigator.clipboard) navigator.clipboard.writeText(t.value).then(done, () => { document.execCommand("copy"); done(); });
  else { document.execCommand("copy"); done(); }
}

draw();
</script>
</body>
</html>
"""

if __name__ == "__main__":
    sys.exit(main())
