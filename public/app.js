const $ = (id) => document.getElementById(id);
const BN = '০১২৩৪৫৬৭৮৯';

const toBn = (n) => String(n).replace(/\d/g, (d) => BN[d]);
const toEn = (s) => String(s).replace(/[০-৯]/g, (d) => BN.indexOf(d));
const todayBn = () =>
  new Date().toLocaleDateString('bn-BD', { day: 'numeric', month: 'long', year: 'numeric' });
const fmtTaka = (n) => '৳ ' + Number(n).toLocaleString('bn-BD');

// Turns spoken/typed amount into a number. Handles Bengali digits and
// simple words like "৫ হাজার", "২ লাখ", "৩ শ", "দেড় হাজার", "আড়াই হাজার".
function parseAmount(text) {
  let s = toEn(text).replace(/[,\s৳]|টাকা|taka/gi, ' ').trim();
  if (/^\d+(\.\d+)?$/.test(s.replace(/\s/g, ''))) return Number(s.replace(/\s/g, ''));

  const words = { 'দেড়': 1.5, 'আড়াই': 2.5, 'সাড়ে': null, 'এক': 1, 'দুই': 2, 'দু': 2, 'তিন': 3, 'চার': 4, 'পাঁচ': 5, 'ছয়': 6, 'সাত': 7, 'আট': 8, 'নয়': 9, 'দশ': 10 };
  const units = { 'লাখ': 100000, 'লক্ষ': 100000, 'হাজার': 1000, 'শো': 100, 'শ': 100, 'শত': 100 };
  let total = 0, current = null, half = false, matched = false;
  for (const tok of s.split(/\s+/).filter(Boolean)) {
    if (tok === 'সাড়ে') { half = true; continue; }
    let num = /^\d+(\.\d+)?$/.test(tok) ? Number(tok) : words[tok];
    // "৫০০০" said as "৫হাজার" (stuck together)
    const stuck = tok.match(/^(\d+(?:\.\d+)?)(লাখ|লক্ষ|হাজার|শো|শত|শ)$/);
    if (stuck) { total += (Number(stuck[1]) + (half ? 0.5 : 0)) * units[stuck[2]]; half = false; matched = true; continue; }
    if (num != null) { current = (current || 0) + num; matched = true; continue; }
    if (units[tok]) {
      total += ((current ?? 1) + (half ? 0.5 : 0)) * units[tok];
      current = null; half = false; matched = true; continue;
    }
  }
  if (current) total += current;
  return matched && total > 0 ? Math.round(total * 100) / 100 : null;
}

/* ---------- List ---------- */
let items = [];

async function load() {
  $('status').textContent = 'লোড হচ্ছে...';
  try {
    const r = await fetch('/api/entries');
    if (!r.ok) throw new Error();
    items = await r.json();
    $('status').textContent = '';
  } catch {
    $('status').textContent = 'ইন্টারনেট সংযোগ দেখুন, তারপর আবার খুলুন।';
  }
  render();
}

function render() {
  const list = $('list');
  list.innerHTML = '';
  $('empty').hidden = items.length > 0;
  let total = 0;
  for (const it of items) {
    if (typeof it.amount === 'number') total += it.amount;
    const li = document.createElement('li');
    li.className = 'item';
    li.innerHTML = `
      <div class="info">
        <div class="name"></div>
        <div class="date"></div>
      </div>
      <div class="amt"></div>
      <button class="del" aria-label="মুছুন">মুছুন</button>`;
    li.querySelector('.name').textContent = it.name;
    li.querySelector('.date').textContent = it.date;
    li.querySelector('.amt').textContent =
      typeof it.amount === 'number' ? fmtTaka(it.amount) : it.amountText;
    li.querySelector('.del').onclick = () => remove(it);
    list.appendChild(li);
  }
  $('total').textContent = fmtTaka(total);
}

async function remove(it) {
  if (!confirm(`${it.name} — ${it.amountText} টাকা\n\nএটা মুছে ফেলবেন?`)) return;
  const r = await fetch('/api/entries/' + it._id, { method: 'DELETE' });
  if (r.ok) { items = items.filter((x) => x._id !== it._id); render(); }
  else alert('মুছা যায়নি, আবার চেষ্টা করুন।');
}

/* ---------- Add form ---------- */
function openSheet() {
  $('form').reset();
  $('date').value = todayBn();
  $('formMsg').textContent = '';
  $('formMsg').className = 'formMsg';
  $('sheet').hidden = false;
}
function closeSheet() { stopListening(); $('sheet').hidden = true; }

$('openAdd').onclick = openSheet;
$('cancel').onclick = closeSheet;

$('form').onsubmit = async (e) => {
  e.preventDefault();
  stopListening();
  const msg = $('formMsg');
  const date = $('date').value.trim() || todayBn();
  const name = $('name').value.trim();
  const amountText = $('amount').value.trim();
  if (!name) { msg.textContent = 'কার কাছে দিয়েছেন, সেটা বলুন।'; return; }
  if (!amountText) { msg.textContent = 'কত টাকা দিয়েছেন, সেটা বলুন।'; return; }

  $('save').disabled = true;
  msg.className = 'formMsg ok';
  msg.textContent = 'সেভ হচ্ছে...';
  try {
    const r = await fetch('/api/entries', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ date, name, amountText, amount: parseAmount(amountText) }),
    });
    if (!r.ok) throw new Error((await r.json()).error);
    items.unshift(await r.json());
    render();
    closeSheet();
  } catch (err) {
    msg.className = 'formMsg';
    msg.textContent = err.message || 'সেভ হয়নি। ইন্টারনেট দেখুন।';
  } finally {
    $('save').disabled = false;
  }
};

/* ---------- Voice input (Bangla) ---------- */
const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
let rec = null, activeBtn = null;

function stopListening() {
  if (rec) { try { rec.abort(); } catch {} }
  rec = null;
  if (activeBtn) activeBtn.classList.remove('listening');
  activeBtn = null;
}

function fillFromSpeech(target, text) {
  text = String(text).trim().replace(/[।.]$/, '');
  const input = $(target);
  if (target === 'amount') {
    const n = parseAmount(text);
    input.value = n != null ? toBn(n) : text;
  } else {
    input.value = text;
  }
}

// Inside the Android APK: native Google voice typing (WebView has no speech API)
window.__androidVoiceResult = (target, text, err) => {
  document.querySelectorAll('.mic').forEach((b) => b.classList.remove('listening'));
  activeBtn = null;
  const msg = $('formMsg');
  if (text) { fillFromSpeech(target, text); msg.textContent = ''; }
  else if (err && err !== 'no-speech') { msg.className = 'formMsg'; msg.textContent = 'মাইক চলছে না। Google অ্যাপ আপডেট করুন।'; }
};

// Long-press the title for 3 seconds to change the server link (APK only)
if (window.AndroidVoice) {
  let t;
  const h1 = document.querySelector('h1');
  h1.addEventListener('touchstart', () => { t = setTimeout(() => AndroidVoice.changeUrl(), 3000); });
  h1.addEventListener('touchend', () => clearTimeout(t));
}

document.querySelectorAll('.mic').forEach((btn) => {
  btn.onclick = () => {
    const msg = $('formMsg');
    if (window.AndroidVoice) {
      btn.classList.add('listening');
      activeBtn = btn;
      AndroidVoice.listen(btn.dataset.target);
      return;
    }
    if (!SR) {
      msg.className = 'formMsg';
      msg.textContent = 'এই ফোনে মাইক চলছে না। Google Chrome দিয়ে খুলুন।';
      return;
    }
    if (activeBtn === btn) { stopListening(); return; }
    stopListening();

    const input = $(btn.dataset.target);
    rec = new SR();
    rec.lang = 'bn-BD';
    rec.interimResults = true;
    rec.maxAlternatives = 1;
    activeBtn = btn;
    btn.classList.add('listening');
    msg.className = 'formMsg ok';
    msg.textContent = 'বলুন... (শেষ হলে চুপ থাকুন)';

    rec.onresult = (ev) => {
      let text = '';
      for (const r of ev.results) text += r[0].transcript;
      fillFromSpeech(btn.dataset.target, text);
    };
    rec.onerror = (ev) => {
      msg.className = 'formMsg';
      msg.textContent = ev.error === 'not-allowed'
        ? 'মাইকের অনুমতি দিন (Allow চাপুন)।'
        : 'শোনা যায়নি, আবার 🎤 চাপুন।';
    };
    rec.onend = () => {
      if (activeBtn === btn) {
        btn.classList.remove('listening');
        activeBtn = null; rec = null;
        if (msg.textContent.startsWith('বলুন')) msg.textContent = '';
      }
    };
    rec.start();
  };
});

/* ---------- Start ---------- */
if ('serviceWorker' in navigator) navigator.serviceWorker.register('sw.js');
load();
