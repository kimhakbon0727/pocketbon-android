/* =====================================================================
   PocketBon 말로 하기
   - 홈 검색창의 🎤 를 누르고 말하거나, 글로 적어도 됨
   - 외부 AI 없이 정해진 규칙 + 비슷한 말 찾기로 해석
   - 전화·문자·저장은 실행 전에 확인 카드를 보여줌 (잘못 들은 부분은 거기서 고침)
   - 못 알아들은 말은 후보를 골라 '기억'시킬 수 있음 (pb-voice-alias, 백업에 포함)
   ===================================================================== */
(function () {
'use strict';
const $ = id => document.getElementById(id);
const esc = mmEsc;
const sq = s => String(s || '').replace(/\s+/g, '').toLowerCase();
const pad = n => String(n).padStart(2, '0');
const ymd = d => d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
const addDays = n => { const d = new Date(); d.setDate(d.getDate() + n); return d; };
const won = n => Number(n || 0).toLocaleString('ko-KR') + '원';
const md = s => { const [, m, d] = s.split('-').map(Number); return m + '월 ' + d + '일'; };

/* ---------- 비슷한 말 찾기 (자모 단위) ---------- */
const jamo = s => sq(s).normalize('NFD');
function similar(a, b) {
  a = jamo(a); b = jamo(b);
  if (!a || !b) return 0;
  let row = Array.from({ length: b.length + 1 }, (_, i) => i);
  for (let i = 1; i <= a.length; i++) {
    const next = [i];
    for (let j = 1; j <= b.length; j++) next[j] = Math.min(row[j] + 1, next[j - 1] + 1, row[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1));
    row = next;
  }
  return 1 - row[b.length] / Math.max(a.length, b.length);
}

/* ---------- 숫자·날짜·시간·금액 ---------- */
const KNUM = { 한: 1, 두: 2, 세: 3, 네: 4, 다섯: 5, 여섯: 6, 일곱: 7, 여덟: 8, 아홉: 9, 열: 10, 열한: 11, 열두: 12 };
const koNums = s => s.replace(/(열두|열한|열|다섯|여섯|일곱|여덟|아홉|한|두|세|네)\s*(?=시(?!험|장|작)|시간)/g, w => KNUM[w.trim()]);
const DOW = '일월화수목금토';

function parseDate(s, past) {   // past: 지난 일(참석·지출)은 연도 없는 날짜를 과거로. → { date, rest } 또는 null
  const hit = (m, d) => ({ date: ymd(d), rest: s.replace(m[0], ' ') });
  let m;
  if ((m = s.match(/(\d{4})년\s*(\d{1,2})월\s*(\d{1,2})일/))) return hit(m, new Date(+m[1], m[2] - 1, +m[3]));
  if ((m = s.match(/(\d{1,2})월\s*(\d{1,2})일(?:에|날)?/))) {
    const t = new Date(); let d = new Date(t.getFullYear(), m[1] - 1, +m[2]);
    if (past) { if (ymd(d) > ymd(t)) d = new Date(t.getFullYear() - 1, m[1] - 1, +m[2]); }
    else if (ymd(d) < ymd(t)) d = new Date(t.getFullYear() + 1, m[1] - 1, +m[2]);
    return hit(m, d);
  }
  if ((m = s.match(/(\d+)\s*(일|주)\s*(뒤|후)(?:에)?/))) return hit(m, addDays(+m[1] * (m[2] === '주' ? 7 : 1)));
  if ((m = s.match(/(오늘|내일|모레|글피|어제)(?:은|는|에)?/))) return hit(m, addDays({ 어제: -1, 오늘: 0, 내일: 1, 모레: 2, 글피: 3 }[m[1]]));
  if ((m = s.match(/(이번\s*주|다음\s*주|담\s*주)?\s*([일월화수목금토])요일(?:날|에)?/))) {
    const now = new Date().getDay(), want = DOW.indexOf(m[2]);
    const mon = x => (x + 6) % 7;   // 월요일 시작
    const n = m[1] && /다음|담/.test(m[1]) ? 7 - mon(now) + mon(want) : (want - now + 7) % 7;
    return hit(m, addDays(n));
  }
  if ((m = s.match(/(?:^|\s)(\d{1,2})일(?:에|날)?(?=\s|$)/))) {
    const t = new Date(); let d = new Date(t.getFullYear(), t.getMonth(), +m[1]);
    if (past) { if (ymd(d) > ymd(t)) d = new Date(t.getFullYear(), t.getMonth() - 1, +m[1]); }
    else if (ymd(d) < ymd(t)) d = new Date(t.getFullYear(), t.getMonth() + 1, +m[1]);
    return hit(m, d);
  }
  return null;
}
function parseTime(s) {   // → { h, min, explicit, rest } 또는 null
  s = koNums(s);
  const m = s.match(/(오전|오후|아침|새벽|낮|점심|저녁|밤)?\s*(?:(\d{1,2})\s*시(?!간)\s*(?:(\d{1,2})\s*분|(반))?|(\d{1,2}):(\d{2}))(?:에|쯤)?/);
  if (!m) return null;
  let h = +(m[2] != null ? m[2] : m[5]); const min = m[4] ? 30 : +(m[3] || m[6] || 0), ap = m[1] || '';
  if (h > 23 || min > 59) return null;
  if (/오후|저녁|낮|점심/.test(ap) && h < 12 && !(/낮|점심/.test(ap) && h >= 10)) h += 12;
  else if (ap === '밤') h = h === 12 ? 0 : h < 12 && h >= 5 ? h + 12 : h;
  else if (/오전|아침|새벽/.test(ap) && h === 12) h = 0;
  return { h, min, explicit: !!ap || h > 12 || m[5] != null, rest: s.replace(m[0], ' ') };
}
function parseMoney(s) {   // → { amount, rest } 또는 null
  const m = s.match(/(?:\d[\d,]*\s*)?[억만천백](?:\s*(?:\d[\d,]*)?\s*[억만천백])*(?:\s*\d[\d,]*)?\s*원|\d[\d,]*\s*원|\d+\s*[만천](?:\s*\d+\s*[천백])*(?=\s|$)/);
  if (!m) return null;
  let total = 0, part = 0, num = 0;
  for (const tok of m[0].replace(/[,\s원]/g, '').match(/\d+|[억만천백]/g) || []) {
    if (/\d/.test(tok)) num = +tok;
    else if (tok === '천') { part += (num || 1) * 1000; num = 0; }
    else if (tok === '백') { part += (num || 1) * 100; num = 0; }
    else { total += (part + num || 1) * (tok === '억' ? 1e8 : 1e4); part = 0; num = 0; }
  }
  total += part + num;
  return total > 0 ? { amount: total, rest: s.replace(m[0], ' ') } : null;
}

/* ---------- 말끝 정리 ---------- */
const clean = s => String(s).replace(/[.?!~]+$/g, '').replace(/\s+/g, ' ').trim();
const TAIL = /\s*(좀|해\s*줄\s*수\s*있(어|니|나요)|해\s*줄래요?|해\s*주라|해\s*주세요|해\s*줘요?|해\s*놔줘?|해\s*둬|해\s*라|해\s*봐|부탁해요?|부탁|줄래요?|주세요|줘요?|해)$/;
const stem = s => { let p; do { p = s; s = s.replace(TAIL, '').trim(); } while (s !== p && s); return s; };
const VERB = /(추가|등록|저장|입력|기록|만들어|만들|넣어|넣|적어|써|올려|잡아)(해)?(\s*놔|\s*둬)?$/;
const dropVerb = s => stem(s).replace(VERB, '').trim();
const dropJosa = s => s.replace(/(을|를)$/, '').trim();
const content = s => dropJosa(s.replace(/\s+/g, ' ').trim().replace(/(이?라고|라는\s*(말|내용|것|거)?)$/, '').trim());

/* ---------- 앱 안의 데이터 접근 ---------- */
const bridge = () => window.Android || {};
const lockKey = tab => localStorage.getItem('pb-pin-' + tab) ? tab : (tab === 'ledger' && localStorage.getItem('pb-ledger-pin')) ? '' : null;
/** 잠긴 탭의 내용은 PIN 을 확인한 뒤에만 보여주거나 바꾼다 */
function gate(tab, fn) {
  const k = lockKey(tab);
  if (k === null) return fn();
  close(); openPinOverlay('verify', fn, k);
}
function goHomeState() { closeCustomView(); mmHide('tp-item'); mmHide('menu-mgr'); mmHide('menu-edit'); closeFav(); }
function tab(id) { close(); goHomeState(); window.switchTab(id); }
const done = msg => { showToast('✅ ' + msg); return msg; };
function contacts() {
  try {
    const seen = new Set();
    return JSON.parse(bridge().contacts ? bridge().contacts() : '[]').filter(c => { const k = sq(c.name) + String(c.number).replace(/\D/g, ''); return c.number && !seen.has(k) && seen.add(k); });
  } catch (e) { return []; }
}
function findPeople(name) {
  const n = sq(name).replace(/(님|씨)$/, ''); if (!n) return [];
  const all = contacts();
  let L = all.filter(c => sq(c.name) === n);
  if (!L.length) L = all.filter(c => sq(c.name).includes(n));
  if (!L.length) L = all.map(c => [similar(c.name, n), c]).filter(x => x[0] >= 0.7).sort((a, b) => b[0] - a[0]).map(x => x[1]);
  return L.slice(0, 6);
}

/* ---------- 열 수 있는 곳 ---------- */
const TAB_ALIAS = { bday: ['노래모임', '모임', '멤버', '명단', '참석'], calc: ['계산기', '계산'], memo: ['메모', '메모장', '할일', '노래목록', '애창곡'], ledger: ['가계부', '지출내역', '수입내역'], calendar: ['달력', '캘린더', '일정', '스케줄'], dday: ['디데이', 'd-day', '기념일'], settings: ['설정', '환경설정', '백업설정'] };
function targets() {
  const L = [], add = (id, label, names, go) => L.push({ id, label, names: [label, ...names], go });
  ALL_TABS.forEach(t => add('tab:' + t.id, t.label, TAB_ALIAS[t.id] || [], () => tab(t.id)));
  const page = u => () => { close(); goPage('/assets/' + u); };
  add('p:phone', '전화', ['다이얼', '키패드', '전화앱'], page('phone.html'));
  add('p:sms', '문자', ['메시지', '메세지', '문자함'], page('phone.html#sms'));
  add('p:alarm', '알람', ['시계', '알람목록'], page('clock.html'));
  add('p:world', '세계시계', ['세계시간'], page('clock.html#world'));
  add('p:sw', '스톱워치', ['초시계'], page('clock.html#sw'));
  add('p:timer', '타이머', [], page('clock.html#timer'));
  EXTRA_APPS.forEach(t => add('a:' + t.id, t.label, t.id === 'camera' ? ['사진기'] : t.id === 'gallery' ? ['사진첩', '앨범'] : t.id === 'recorder' ? ['녹음기'] : t.id === 'kakaotalk' ? ['카톡'] : [], () => { close(); openApp(t.id); }));
  menuCustom.forEach(c => add('c:' + c.id, c.name, [], () => { close(); goHomeState(); openCustom(c.id); }));
  bookmarks.forEach(b => add('b:' + b.url, b.name, [], () => { close(); if (bridge().openUrl) bridge().openUrl(b.url); else window.open(b.url, '_blank'); }));
  add('x:fav', '즐겨찾기', ['북마크'], () => { close(); goHomeState(); window.switchTab('home'); openFav(); });
  add('x:menu', '메뉴 관리', ['메뉴설정'], () => { close(); goHomeState(); openMenuMgr(); });
  add('x:tpl', '템플릿', ['메뉴만들기', '새메뉴'], () => { close(); goHomeState(); openMenuMgr(); openTplPicker(); });
  return L;
}
function matchTargets(text) {
  const c = sq(text), hits = [];
  targets().forEach(t => {
    let best = 0;
    t.names.forEach(n => {
      const k = sq(n); if (!k) return;
      if (c === k) best = Math.max(best, 100 + k.length);
      else if (k.length > 1 && c.includes(k)) best = Math.max(best, 50 + k.length);
      else { const r = similar(c, k); if (r >= 0.55) best = Math.max(best, r * 40); }
    });
    if (best) hits.push([best, t]);
  });
  return hits.sort((a, b) => b[0] - a[0]);
}
const OPEN = /(열어|열기|보여|켜|틀어|실행|이동|가자|들어가|띄워|볼래|보자|확인)/;
const bare = s => stem(s).replace(/\s*(화면|메뉴|페이지|탭|앱)?\s*(을|를|으로|로)?\s*(좀\s*)?(열어|열기|보여|켜|틀어|실행|이동|가자|들어가|가|띄워|볼래|보자|확인)?(\s*해)?$/, '').trim();

/* =====================================================================
   해석: 문장 → 결과
   결과 종류: {run}(바로 실행) / {card}(확인 후 실행) / {answer} / {choices}
   ===================================================================== */
const run = (label, fn) => ({ kind: 'run', label, fn });
const card = (label, fields, fn, ok) => ({ kind: 'card', label, fields, fn, ok: ok || '실행' });
const answer = (text, fn, fnLabel) => ({ kind: 'answer', label: text, fn, fnLabel });
const choices = (label, list) => ({ kind: 'choices', label, list });
const f = (k, label, value, type, options) => ({ k, label, value, type: type || 'text', options });

function callCard(name, number) {
  return card('📞 ' + (name ? name + '님에게 ' : '') + '전화 걸기', [f('num', '전화번호', number, 'tel')], v => {
    if (!bridge().call) return '앱에서만 전화를 걸 수 있어요';
    close(); bridge().call(v.num.replace(/[^\d+*#]/g, ''));
  }, '전화 걸기');
}
function smsCard(name, number, body) {
  return card('💬 ' + (name ? name + '님에게 ' : '') + '문자 보내기', [f('num', '받는 번호', number, 'tel'), f('body', '내용', body, 'long')], v => {
    if (!v.body.trim()) return '내용을 입력해 주세요';
    if (!bridge().sendSms) return '앱에서만 보낼 수 있어요';
    return bridge().sendSms(v.num.replace(/[^\d+*#]/g, ''), v.body.trim()) ? done('문자를 보냈어요') : '전송 실패: 기본 문자앱 설정과 권한을 확인해 주세요';
  }, '보내기');
}
function withPerson(name, make, fallbackTarget) {
  const P = findPeople(name);
  if (P.length === 1) return make(P[0].name, P[0].number);
  if (P.length) return choices('누구를 말하는 걸까요?', P.map(p => ({ label: p.name + '  ' + p.number, result: () => make(p.name, p.number) })));
  return answer('연락처에서 "' + name + '"을(를) 찾지 못했어요', fallbackTarget, '전화 화면 열기');
}
const toPhone = () => { close(); goPage('/assets/phone.html'); };

function doCall(t) {
  if (!/(전화|통화)|(한테|에게)\s*(좀\s*)?(걸어|연결)/.test(t) || (parseMoney(t) && /(샀|썼|결제|지출|냈)/.test(t))) {
    if (!(/연락처/.test(t) && /찾|알려|뭐/.test(t))) return null;
  }
  if (/(기록|목록|내역|부재중)/.test(t)) return run('통화 기록 열기', toPhone);
  if (/전화\s*번호|연락처/.test(t) && /(뭐|알려|몇|찾)/.test(t)) {
    const n = stem(t).replace(/전화\s*번호|연락처(에서|에)?|뭐(야|지|니)?|알려|찾아|찾기|몇\s*번(이야)?/g, ' ').replace(/(의|을|를|은|는)(?=\s|$)/g, ' ').replace(/\s+/g, ' ').trim(), P = findPeople(n);
    return P.length ? answer(P.map(p => p.name + ' ' + p.number).join('\n'), () => { const r = callCard(P[0].name, P[0].number); show(r); }, P[0].name + '에게 전화') : answer('"' + n + '" 연락처를 못 찾았어요');
  }
  const num = t.match(/\+?\d[\d\s\-]{2,}\d/);
  if (num) return callCard('', num[0].replace(/[\s\-]/g, ''));
  const name = stem(t).replace(/(전화|통화)\s*(을|를)?\s*(좀\s*)?(걸어|걸기|해|하기|연결)?/g, ' ').replace(/걸어|연결/g, ' ').replace(/(한테|에게|께|이랑|랑|하고|에)(?=\s|$)/g, ' ').replace(/\s+/g, ' ').trim();
  if (!name || /^(열어|보여|켜|앱|화면|창)/.test(name)) return run('전화 화면 열기', toPhone);
  return withPerson(name, (n, num) => callCard(n, num), toPhone);
}

function doSms(t) {
  if (!/(문자|메시지|메세지)/.test(t)) return null;
  const sendWord = /(보내|전송|남겨|넣어)|(문자|메시지|메세지)\s*(해|해줘|해\s*주세요)$|라고\s*(문자|메시지|메세지)/.test(t);
  const m = t.match(/^(.+?)\s*(?:한테|에게|께)\s*(.*)$/);
  const num = t.match(/\d[\d\s\-]{5,}\d/);
  if (!sendWord && !m) return run('문자 화면 열기', () => { close(); goPage('/assets/phone.html#sms'); });
  let who = m ? m[1] : num ? num[0] : '', body = m ? m[2] : t.replace(num ? num[0] : '', ' ').replace(/^\s*(번?으?로|에)/, '');
  who = who.replace(/(문자|메시지|메세지)(을|를)?/g, '').trim();
  body = body.replace(/^\s*(문자|메시지|메세지)(를|을|로)?\s*(?=.)/, '')
    .replace(/\s*(이?라고|하고)?\s*(문자|메시지|메세지)?\s*(를|을|로)?\s*(좀\s*)?(하나\s*)?(보내|전송|남겨|넣어)?\s*(해)?\s*(줘요?|주세요|줄래|라)?$/, '')
    .replace(/(다)고$/, '$1').replace(/^(문자|메시지|메세지)$/, '').trim();
  if (!who) return run('문자 화면 열기', () => { close(); goPage('/assets/phone.html#sms'); });
  const digits = who.replace(/[\s\-번]/g, '');
  if (/^\+?\d{3,}$/.test(digits)) return smsCard('', digits, body);
  return withPerson(who, (n, num) => smsCard(n, num, body), () => { close(); goPage('/assets/phone.html#sms'); });
}

function doAlarm(t) {
  const timer = /타이머/.test(t) || /\d+\s*(초|분|시간)\s*(\d+\s*(초|분)\s*)?(뒤|후)에?\s*(알려|깨워|알람)/.test(koNums(t));
  if (timer) {
    const s = koNums(t), g = re => +(s.match(re) || [0, 0])[1];
    const sec = g(/(\d+)\s*시간/) * 3600 + g(/(\d+)\s*분/) * 60 + g(/(\d+)\s*초/) + (/시간\s*반/.test(s) ? 1800 : /분\s*반/.test(s) ? 30 : 0);
    if (!sec) return run('타이머 열기', () => { close(); goPage('/assets/clock.html#timer'); });
    return card('⏲️ 타이머 시작', [f('min', '분', Math.floor(sec / 60), 'num'), f('sec', '초', sec % 60, 'num')], v => {
      const ms = ((+v.min || 0) * 60 + (+v.sec || 0)) * 1000;
      if (ms <= 0) return '시간을 입력해 주세요';
      if (!bridge().timerSet) return '앱에서만 쓸 수 있어요';
      const id = loadJson('pb_tid', 0) + 1, end = Date.now() + ms, L = loadJson('pb_tm', []);   // clock.html 과 같은 저장 형식
      localStorage.setItem('pb_tid', JSON.stringify(id));
      L.unshift({ id, label: '', total: ms, end, rem: ms });
      localStorage.setItem('pb_tm', JSON.stringify(L));
      bridge().timerSet(String(id), String(end), '');
      return done('타이머를 시작했어요');
    }, '시작');
  }
  if (!/(알람|깨워|모닝콜)/.test(t)) return null;
  const tm = parseTime(t);
  if (!tm || /(끄|꺼|삭제|지워|해제|목록)/.test(t)) return run('알람 화면 열기', () => { close(); goPage('/assets/clock.html'); });
  let h = tm.h;
  if (!tm.explicit && h >= 1 && h <= 12 && !parseDate(t)) {   // 오전/오후를 안 말하면 가장 가까운 시각
    const now = new Date(), cur = now.getHours() * 60 + now.getMinutes();
    const wait = x => (x * 60 + tm.min - cur + 1440) % 1440;
    h = wait(h % 12) <= wait(h % 12 + 12) ? h % 12 : h % 12 + 12;
  }
  const days = /매일|날마다/.test(t) ? [0, 1, 2, 3, 4, 5, 6] : /평일/.test(t) ? [1, 2, 3, 4, 5] : /주말/.test(t) ? [0, 6]
    : /마다|매주/.test(t) ? [...t.matchAll(/([일월화수목금토])요일/g)].map(m => DOW.indexOf(m[1])).sort() : [];
  const d = !days.length && parseDate(tm.rest);
  const far = d && d.date > ymd(addDays(1));
  if (far) return answer('알람은 요일 반복이나 24시간 안의 시각만 맞출 수 있어요. ' + md(d.date) + '은 일정으로 저장해 주세요.', () => show(scheduleCard('알람', d.date, tm)), '일정으로 저장');
  const label = stem(tm.rest.replace(/(매일|날마다|평일|주말|매주|마다|오늘|내일|[일월화수목금토]요일)(에|은|는)?/g, ' ')).replace(/(알람|모닝콜|깨워|맞춰|맞춰놔|설정|등록|추가|켜|울려)(을|를)?/g, ' ').replace(/(^|\s)(에|로|으로|좀)(?=\s|$)/g, ' ').replace(/\s+/g, ' ').trim();
  return card('⏰ 알람 맞추기' + (days.length ? ' · ' + (days.length === 7 ? '매일' : days.map(i => DOW[i]).join('·')) : ' · 한 번'), [f('time', '시각', pad(h) + ':' + pad(tm.min), 'time'), f('label', '이름', label)], v => {
    if (!bridge().alarmSave) return '앱에서만 쓸 수 있어요';
    const [hh, mm] = v.time.split(':').map(Number);
    const r = bridge().alarmSave(JSON.stringify({ id: 0, h: hh, m: mm, days, on: true, label: v.label.trim(), sound: true, vib: true, snooze: true, snoozeMin: 5, snoozeMax: 3, soundUri: '', soundName: '', vol: 100, rise: false }));
    return r && r !== '0' ? done(v.time + ' 알람을 맞췄어요') : '알람 저장에 실패했어요';
  }, '맞추기');
}

/* ----- 노래 모임 ----- */
const memberFind = name => {
  const k = sq(name).replace(/님$/, '');
  let L = bdMembers.filter(m => sq(m.name) === k);
  if (!L.length && k.length > 1) L = bdMembers.filter(m => sq(m.name).includes(k) || similar(m.name, k) >= 0.75);
  return L;
};
function memberAddCard(raw, date) {
  const parts = raw.split(/\s+/).filter(Boolean);
  const name = (parts.shift() || '').replace(/(이라는|라는|님)$/, '');
  return card('🎵 노래 모임에 추가', [f('name', '닉네임', name), f('info', '나이·지역·성별', parts.join(' ')), f('last', '마지막 참석일', date || ymd(new Date()), 'date'), f('staff', '운영진', false, 'check')], v => {
    const n = v.name.trim();
    if (!n) return '닉네임을 입력해 주세요';
    if (bdMembers.some(x => bdNameKey(x.name) === bdNameKey(n))) return '이미 등록된 멤버예요: ' + n;
    const m = { id: bdNewId(), name: n, info: v.info.trim() };
    if (v.staff) m.staff = true; else { m.last = v.last || ymd(new Date()); bdLog(m, 'attend', '', m.last); }
    bdMembers.push(m); bdSaveMembers(); bdRenderList();
    return done(n + '님을 추가했어요');
  }, '추가');
}
function memberPick(name, make) {
  const L = memberFind(name);
  if (L.length === 1) return make(L[0]);
  if (L.length) return choices('어느 분인가요?', L.slice(0, 6).map(m => ({ label: m.name + ' ' + (m.info || ''), result: () => make(m) })));
  return answer('명단에서 "' + name + '"님을 찾지 못했어요', () => tab('bday'), '노래 모임 열기');
}
function doMember(t) {
  const group = /(노래\s*모임|모임\s*(명단|멤버|회원)?에|모임\s*명단|멤버|명단)/;
  const attend = /(참석|출석|나왔|(^|\s)왔어)/.test(t) && !parseMoney(t);
  if (/(마감|임박)/.test(t) && /(누구|알려|보여|누가|명단|사람)/.test(t)) return { kind: 'locked', tab: 'bday', make: () => {
    const soon = bdMembers.filter(m => !m.staff).map(m => Object.assign({}, m, bdStatus(m))).filter(m => m.left <= bdBefore()).sort((a, b) => a.left - b.left);
    return answer(soon.length ? soon.map(m => m.name + (m.left < 0 ? ' (지남 ' + -m.left + '일)' : m.left === 0 ? ' (오늘)' : ' (D-' + m.left + ')')).join('\n') : '마감이 임박한 분이 없어요', () => tab('bday'), '노래 모임 열기');
  } };
  const s = stem(t);
  if (group.test(t) && /(추가|등록|넣|가입)/.test(t)) {
    const d = parseDate(s, true);
    const rest = (d ? d.rest : s).replace(/(노래\s*)?모임\s*(명단|멤버|회원)?\s*(에다가|에다|에)?|명단\s*에?|(새|신규)\s*(멤버|회원)(으?로)?|멤버\s*(로|에)?|회원\s*(으로|에)?/g, ' ')
      .replace(/(추가|등록|가입|넣어|넣기|넣)(해)?(\s*놔|\s*둬)?/g, ' ').replace(/라는\s*(사람|분|친구)/g, ' ').replace(/(을|를)(?=\s|$)/g, ' ').trim();
    return { kind: 'locked', tab: 'bday', make: () => memberAddCard(rest, d && d.date) };
  }
  if (attend && !/(일정|알람|메모|문자|전화)/.test(t)) {
    const d = parseDate(s, true);
    const name = (d ? d.rest : s).replace(/(노래\s*)?모임\s*(에서|에)?|참석|출석|처리|체크|했어|했음|함|왔어|나왔어|나왔음|나왔|언제|마지막|으?로/g, ' ').replace(/(님)?(이|가|은|는|을|를)?(?=\s|$)/g, ' ').replace(/\s+/g, ' ').trim();
    if (!name) return run('노래 모임 열기', () => tab('bday'));
    const ask = /(언제|며칠|얼마)/.test(t);
    return { kind: 'locked', tab: 'bday', make: () => memberPick(name, m => ask
      ? answer(m.name + '님 마지막 참석: ' + (m.last ? md(m.last) : '기록 없음'), () => tab('bday'), '노래 모임 열기')
      : card('✅ ' + m.name + '님 참석 처리', [f('date', '참석 날짜', d ? d.date : ymd(new Date()), 'date')], v => {
          if (m.staff) return '운영진은 참석 처리가 필요 없어요';
          m.last = v.date; m.excuse = ''; m.ext = 0; bdLog(m, 'attend', '', v.date); bdSaveMembers(); bdRenderList();
          return done(m.name + '님 ' + md(v.date) + ' 참석 처리');
        }, '처리')) };
  }
  return null;
}

/* ----- 가계부 ----- */
function monthSum(off) {
  const t = new Date(), d = new Date(t.getFullYear(), t.getMonth() + off, 1), y = d.getFullYear(), m = d.getMonth() + 1;
  const all = ledger.filter(l => l.date.startsWith(y + '-' + pad(m)))
    .concat(recurringItems.map(r => Object.assign({}, r, { date: recurringDateFor(r, y, m) })).filter(r => recurringActive(r, r.date)));
  const sum = type => all.filter(l => l.type === type).reduce((s, l) => s + l.amount, 0);
  return { m, income: sum('income'), expense: sum('expense') };
}
function doLedger(t) {
  const money = parseMoney(t);
  if (!money) {
    if (/(지출|수입|가계부|얼마\s*(썼|벌)|잔액|쓴\s*돈)/.test(t) && /(얼마|알려|합계|총|잔액)/.test(t)) return { kind: 'locked', tab: 'ledger', make: () => {
      const s = monthSum(/지난\s*달|저번\s*달/.test(t) ? -1 : 0);
      return answer(s.m + '월\n수입 ' + won(s.income) + '\n지출 ' + won(s.expense) + '\n잔액 ' + won(s.income - s.expense), () => tab('ledger'), '가계부 열기');
    } };
    return null;
  }
  if (!/(가계부|지출|수입|썼|씀|샀|결제|냈|받았|벌었|월급|들어왔|입금|용돈)/.test(t)) return null;
  const type = /(수입|받았|벌었|월급|들어왔|입금)/.test(t) ? 'income' : 'expense';
  const d = parseDate(money.rest, true);
  let desc = stem(d ? d.rest : money.rest).replace(/(가계부\s*(에다가|에다|에)?|지출|수입|추가|등록|기록|입력|적어|넣어|썼어요?|썼음|썼다|씀|샀어|샀음|결제|냈어|받았어|벌었어|들어왔어|입금됐어)(해)?/g, ' ')
    .replace(/(으로|로|에서|에|를|을)(?=\s|$)/g, ' ').replace(/\s+/g, ' ').trim();
  const cats = allCats(type), words = desc.split(' ').map(w => w.replace(/(비|값|요금|대금)$/, '')).filter(w => w.length > 1);
  const cat = cats.find(c => words.some(w => c.includes(w))) || (/월급/.test(t) && cats.find(c => /급여|월급/.test(c))) || (/커피|카페/.test(t) && cats.find(c => c.includes('카페'))) || (/밥|점심|저녁/.test(t) && cats.find(c => c.includes('식비'))) || cats.find(c => c.includes('기타')) || cats[0];
  return { kind: 'locked', tab: 'ledger', make: () => card('💰 가계부에 ' + (type === 'income' ? '수입' : '지출') + ' 추가', [f('desc', '내용', desc || (type === 'income' ? '수입' : '지출')), f('amount', '금액', money.amount, 'num'), f('cat', '분류', cat, 'select', cats), f('date', '날짜', d ? d.date : ymd(new Date()), 'date')], v => {
    const amount = +v.amount;
    if (!v.desc.trim() || !(amount > 0) || !v.date) return '내용·금액·날짜를 확인해 주세요';
    ledger.unshift({ id: Date.now(), type, desc: v.desc.trim(), amount, date: v.date, cat: v.cat }); saveLedger(); renderLedger();
    return done(won(amount) + ' 기록했어요');
  }, '추가') };
}

/* ----- 일정·디데이 ----- */
function scheduleCard(title, date, tm) {
  let h = tm ? tm.h : null;
  if (tm && !tm.explicit && h >= 1 && h <= 7) h += 12;
  return card('🗓️ 일정 추가', [f('title', '제목', title), f('date', '날짜', date || ymd(new Date()), 'date'), f('time', '시간 (비우면 하루 종일)', tm ? pad(h) + ':' + pad(tm.min) : '', 'time')], v => {
    if (!v.title.trim() || !v.date) return '제목과 날짜를 확인해 주세요';
    (schedules[v.date] = schedules[v.date] || []).push({ id: Date.now(), title: v.title.trim(), dateFrom: v.date, dateTo: v.date, allday: !v.time, start: v.time, end: '', color: 1 });
    saveSchedules(); renderCal();
    return done(md(v.date) + ' 일정을 저장했어요');
  }, '저장');
}
function doSchedule(t) {
  const d = parseDate(t);
  if (/(디데이|d-?day)/i.test(t) || /며칠\s*남/.test(t)) {
    if (d && !/며칠/.test(t)) {
      const title = dropVerb(d.rest).replace(/(디데이|d-?day)\s*(에|로)?/ig, '').replace(/(^|\s)(에|로)(?=\s|$)/g, ' ').trim();
      return card('🚩 디데이 추가', [f('title', '이름', title), f('date', '날짜', d.date, 'date')], v => {
        if (!v.title.trim() || !v.date) return '이름과 날짜를 확인해 주세요';
        ddays.push({ id: Date.now(), title: v.title.trim(), date: v.date, repeat: false, since: false }); saveDdays(); renderDdays();
        return done('디데이를 추가했어요');
      }, '추가');
    }
    const q = stem(t).replace(/(디데이|d-?day|며칠|남았\S*|얼마나|까지|몇\s*일|알려|보여|열어|확인)/ig, '').trim();
    if (!q) return run('디데이 열기', () => tab('dday'));
    return { kind: 'locked', tab: 'dday', make: () => {
      const hit = ddays.filter(x => sq(x.title).includes(sq(q)) || sq(q).includes(sq(x.title)) || similar(x.title, q) >= 0.7);
      if (hit.length) return answer(hit.map(x => { const c = ddCalc(x); return x.title + ' ' + (x.since ? c.days + '일째' : ddLabel(c.diff)); }).join('\n'), () => tab('dday'), '디데이 열기');
      const fixed = { 크리스마스: [12, 25], 새해: [1, 1], 설날: null }[q];
      if (fixed) { const now = new Date(); let x = new Date(now.getFullYear(), fixed[0] - 1, fixed[1]); if (ymd(x) < ymd(now)) x.setFullYear(x.getFullYear() + 1); return answer(q + '까지 ' + Math.round((x - new Date(now.getFullYear(), now.getMonth(), now.getDate())) / 86400000) + '일 남았어요'); }
      return answer('디데이에 "' + q + '"이(가) 없어요', () => tab('dday'), '디데이 열기');
    } };
  }
  const tm = parseTime(t);
  const isSched = /(일정|스케줄|약속)/.test(t);
  if (isSched && /(뭐|알려|있어|있나|확인|보여줘?$|읽어)/.test(t) && !/(추가|등록|잡아|넣|저장|만들)/.test(t)) {
    const from = d ? d.date : ymd(new Date()), week = /이번\s*주/.test(t) && !d;
    return { kind: 'locked', tab: 'calendar', make: () => {
      const keys = Object.keys(schedules).filter(k => week ? k >= from && k <= ymd(addDays(6)) : k === from).sort();
      const lines = keys.flatMap(k => schedules[k].map(x => (week ? md(k) + ' ' : '') + (x.start ? x.start + ' ' : '') + x.title));
      return answer((week ? '7일 안의 일정' : md(from) + ' 일정') + '\n' + (lines.join('\n') || '없어요'), () => tab('calendar'), '달력 열기');
    } };
  }
  if (isSched || (d && tm && /(추가|등록|잡아|저장)/.test(t))) {
    if (!/(추가|등록|잡아|넣|저장|만들)/.test(t) && !d && !tm) return run('달력 열기', () => tab('calendar'));
    let rest = d ? d.rest : t; const tm2 = parseTime(rest); if (tm2) rest = tm2.rest;
    const title = dropJosa(dropVerb(rest).replace(/(일정|스케줄)\s*(에|으로|로)?\s*(을|를)?/g, ' ').replace(/(^|\s)(에|로)(?=\s|$)/g, ' ').replace(/\s+/g, ' ').trim()) || '일정';
    return { kind: 'locked', tab: 'calendar', make: () => scheduleCard(title, d && d.date, tm2) };
  }
  return null;
}

/* ----- 메모·할 일·노래 ----- */
function memoCard(text) {
  return { kind: 'locked', tab: 'memo', make: () => card('📝 메모 저장', [f('text', '내용', text, 'long')], v => {
    if (!v.text.trim()) return '내용을 입력해 주세요';
    memos.unshift({ id: Date.now(), text: v.text.trim(), date: new Date().toISOString(), pinned: false }); saveMemos(); renderMemos();
    return done('메모했어요');
  }, '저장') };
}
function taskCard(text, due) {
  return { kind: 'locked', tab: 'memo', make: () => card('✅ 할 일 추가', [f('text', '할 일', text), f('due', '마감일 (선택)', due || '', 'date')], v => {
    if (!v.text.trim()) return '내용을 입력해 주세요';
    tasks.unshift({ id: Date.now(), text: v.text.trim(), done: false, date: new Date().toISOString(), pinned: false, due: v.due }); saveTasks(); renderTasks();
    return done('할 일을 추가했어요');
  }, '추가') };
}
const openMemoPanel = p => () => { tab('memo'); switchMemoTab(p); };
function doNotes(t) {
  let m;
  if (/(할\s*일|투두)/.test(t)) {
    if (!/(추가|등록|넣|적|써|저장)/.test(t)) return run('할 일 열기', openMemoPanel('task'));
    const d = parseDate(t);
    const x = content(dropVerb((d ? d.rest : t).replace(/(할\s*일|투두)\s*(목록|리스트)?\s*(에다가|에다|에|로|으로)?/g, ' ')));
    return taskCard(x, d && d.date);
  }
  if (/메모/.test(t) || /(적어|받아\s*써)\s*(놔|둬)?\s*(줘|주세요)?$/.test(t)) {
    if (/(열|보여|확인|목록|찾)/.test(t) && !/(라고|적|써|저장|추가|남겨)/.test(t)) return run('메모 열기', openMemoPanel('memo'));
    m = t.match(/^메모(?:장)?\s*(?:에|해\s*줘|해\s*놔|해\s*둬|해)?\s+(.+)$/);
    let x = m ? m[1] : t.replace(/\s*메모(장)?\s*(에다가|에다|에|로|를|을)?\s*/g, ' ');
    x = stem(x.trim()).replace(/(남겨|적어|받아\s*써|저장|추가|써)(\s*놔|\s*둬)?$/, '').trim();
    x = content(stem(x));
    return x ? memoCard(x) : run('메모 열기', openMemoPanel('memo'));
  }
  if ((m = t.match(/(?:노래\s*(?:목록|리스트)|애창곡)\s*(?:에다가|에다|에)?\s*(.+)/)) && /(추가|등록|넣|저장)/.test(t)) {
    const x = content(dropVerb(m[1]));
    return { kind: 'locked', tab: 'memo', make: () => run('노래 추가 창 열기', () => { openMemoPanel('song')(); openAddModal('song'); $('song-title').value = x; }) };
  }
  return null;
}

/* ----- 내가 만든 메뉴 (템플릿) ----- */
function doCustom(t) {
  const c = sq(t);
  const named = menuCustom.filter(x => x.name && c.includes(sq(x.name))).sort((a, b) => b.name.length - a.name.length)[0]
    || menuCustom.find(x => x.tpl === 'count' && c.includes(sq(x.name).charAt(0)) && /물/.test(x.name) && /물.*(마셨|마심|한잔)/.test(c));
  if (!named || /(일정|알람|타이머|문자|전화|메모)/.test(sq(t).replace(sq(named.name), ''))) return null;
  const open = () => { close(); goHomeState(); openCustom(named.id); };
  const rest = content(dropVerb(t.replace(new RegExp(named.name.split(/\s+/).map(w => w.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')).join('\\s*') + '\\s*(게시판|목록|리스트|메뉴)?\\s*(에다가|에다|에|에서|을|를)?', 'i'), ' ')));
  const adding = /(추가|등록|넣|적|써|기록|글|입력|남겨)/.test(t);
  if (named.tpl === 'count' && /(마셨|마심|한\s*잔|올려|추가|플러스|더해|체크|했어|카운트)/.test(t))
    return card('➕ ' + named.name, [f('n', '더할 횟수', 1, 'num')], v => {
      const d = named.data, n = Math.round(+v.n || 0), k = ymd(new Date());
      if (d.daily) d.log[k] = Math.max(0, (d.log[k] || 0) + n); else d.n = Math.max(0, (d.n || 0) + n);
      saveMenu(); if (cvId === named.id) renderCustomView();
      return done(named.name + ' ' + (d.daily ? d.log[k] : d.n));
    }, '더하기');
  if (named.tpl === 'pick' && /(뽑|골라|추천|정해|뭐)/.test(t)) {
    const o = named.data.options;
    return o.length < 2 ? run(named.name + ' 열기', open) : answer('🎲 ' + o[Math.floor(Math.random() * o.length)], open, named.name + ' 열기');
  }
  if (adding && named.tpl === 'list') return card('✅ ' + named.name + '에 추가', [f('t', '항목 (쉼표로 여러 개)', rest)], v => {
    const L = v.t.split(',').map(x => x.trim()).filter(Boolean); if (!L.length) return '항목을 입력해 주세요';
    const items = named.data.items = named.data.items || []; L.forEach(x => items.push({ t: x, d: false }));
    saveMenu(); return done(named.name + '에 ' + L.length + '개 추가');
  }, '추가');
  if (adding && named.tpl === 'board') return run(named.name + ' 글쓰기', () => {
    open(); document.querySelector('#cv-body [data-act=new]').click();
    const title = rest.replace(/(^|\s)(새\s*)?글(쓰기)?(?=\s|$)/g, ' ').trim(); $('tp-pt').value = title;
  });
  if (adding && named.tpl === 'rec') return run(named.name + ' 새 기록', () => {
    open(); document.querySelector('#cv-body [data-act=new]').click();
    const money = parseMoney(rest), body = (money ? money.rest : rest).replace(/(새\s*)?기록/g, '').trim();
    const el = $('tpf-title') || document.querySelector('#tp-body input[type=text]'); if (el) el.value = body;
    if (money && $('tpf-amt')) $('tpf-amt').value = money.amount;
  });
  return run(named.name + ' 열기', open);
}

/* ----- 간단한 질문·앱 동작 ----- */
function doSimple(t) {
  const c = sq(t);
  if (/(도움말|사용법|뭐(를)?할수있|무슨말|어떻게말|명령어|뭐라고말)/.test(c)) return { kind: 'help', label: '이렇게 말해 보세요' };
  if (/^(지금)?(몇시|시간)(야|이야|지|니|알려.*)?$|지금몇시/.test(c)) { const d = new Date(); return answer(d.getHours() + '시 ' + d.getMinutes() + '분이에요'); }
  if (/^(오늘)?(며칠|몇일|날짜|무슨요일)|오늘(이)?(며칠|몇일|날짜|무슨요일)/.test(c)) { const d = new Date(); return answer((d.getMonth() + 1) + '월 ' + d.getDate() + '일 ' + DOW[d.getDay()] + '요일이에요'); }
  const m = t.replace(/,/g, '').match(/(-?\d+(?:\.\d+)?)\s*(더하기|플러스|\+|빼기|마이너스|-|곱하기|곱|\*|×|x|나누기|÷|\/)\s*(\d+(?:\.\d+)?)/);
  if (m && !/\d-\d{3,4}-\d/.test(t) && !/전화|문자/.test(t)) {
    const a = +m[1], b = +m[3], o = m[2];
    const r = /더하|플러|\+/.test(o) ? a + b : /빼|마이|-/.test(o) ? a - b : /곱|\*|×|x/.test(o) ? a * b : a / b;
    return answer(isFinite(r) ? m[0] + ' = ' + parseFloat(r.toPrecision(12)).toLocaleString('ko-KR') : '0으로는 나눌 수 없어요', () => tab('calc'), '계산기 열기');
  }
  if (/(라이트|밝은|화이트)(모드|테마|화면)/.test(c)) return run('라이트 모드', () => { setTheme('light'); close(); });
  if (/(다크|어두운|블랙|야간)(모드|테마|화면)/.test(c)) return run('다크 모드', () => { setTheme('dark'); close(); });
  if (/백업(해|하기|해줘|해주세요|좀해)/.test(c) || c === '백업') return run('지금 백업', () => { close(); backupData(); });
  if (/^(홈|처음|메인)(화면)?(으?로)?(가|가줘|이동.*)?$|^(닫아|꺼)(줘)?$/.test(c)) return run('홈으로', () => tab('home'));
  const q = t.match(/^(.+?)\s*(?:을|를)?\s*(?:(네이버|구글)(?:에서)?\s*)?(?:검색|찾아)(?:해)?\s*(?:줘|주세요|봐|볼래)?$/) || t.match(/^(네이버|구글)(?:에서)?\s+(.+?)\s*(검색|찾아).*$/);
  if (q && !/(연락처|전화|문자)/.test(t)) {
    const rev = /^(네이버|구글)$/.test(q[1]), word = rev ? q[2] : q[1], engine = rev ? q[1] : q[2];
    return run('"' + word + '" 검색', () => search(word, engine));
  }
  return null;
}
function search(word, engine) {
  const u = (engine === '구글' ? 'https://www.google.com/search?q=' : 'https://search.naver.com/search.naver?query=') + encodeURIComponent(word);
  close(); if (bridge().openUrl) bridge().openUrl(u); else window.open(u, '_blank');
}
const APP_KO = { 유튜브: 'youtube', 유투브: 'youtube', 인스타: 'instagram', 인스타그램: 'instagram', 넷플릭스: 'netflix', 크롬: 'chrome', 지메일: 'gmail', 페이스북: 'facebook', 티맵: 'tmap', 밴드: 'band', 줌: 'zoom' };
function doOpen(t, strong) {
  const b = bare(t), hits = matchTargets(b || t);
  if (hits.length && (hits[0][0] >= (strong ? 30 : 100) || (hits[0][0] >= 50 && b.length <= hits[0][0] - 50 + 3))) return run(hits[0][1].label + ' 열기', hits[0][1].go);
  if (strong && b && bridge().installedApps) {
    let apps = []; try { apps = JSON.parse(bridge().installedApps()); } catch (e) {}
    const spoken = sq(b), k = APP_KO[spoken] || spoken;
    const hit = apps.find(a => sq(a.l) === k) || apps.find(a => k.length > 1 && sq(a.l).includes(k)) || apps.find(a => similar(a.l, k) >= 0.75);
    if (hit) return run(hit.l + ' 앱 열기', () => { close(); bridge().openPkg(hit.p); });
  }
  return null;
}

function interpret(input) {
  const t = clean(input).replace(/^(포켓\s*본|pocketbon)\s*(아|야)?\s*/i, '');
  if (!t) return null;
  const alias = loadJson('pb-voice-alias', {})[sq(t)];
  if (alias) { const x = targets().find(v => v.id === alias); if (x) return run(x.label + ' 열기', x.go); }
  const memoFirst = /^메모|메모\s*(해|해줘|해\s*놔|해\s*둬|남겨|해\s*주세요|저장|추가)(\s*(줘|놔|둬|주세요))?$|(할\s*일|투두).*(추가|등록|넣|적)/.test(t);
  if (!memoFirst && /(삭제|지워|지우|없애)/.test(t)) return doOpen(t.replace(/(에서|을|를)?\s*(삭제|지워|지우|없애).*$/, ''), true) || answer('삭제는 실수를 막으려고 화면에서 직접 해 주세요');
  const order = memoFirst ? [doNotes] : [doSimple, doCustom, doSms, doAlarm, doMember, doSchedule, doNotes, doCall, doLedger];
  for (const step of order) { const r = step(t); if (r) return r; }
  return doOpen(t, OPEN.test(t)) || doOpen(t, false);
}

/* ---------- 화면 ---------- */
document.head.insertAdjacentHTML('beforeend', `<style>
  #vc { z-index:270; }
  .vc-mic-btn { flex:none; background:none; border:none; font-size:22px; cursor:pointer; padding:4px 0 4px 6px; }
  .vc-bar { display:flex; gap:8px; margin-bottom:12px; }
  .vc-bar .mm-in { margin:0; flex:1; min-width:0; }
  .vc-go { flex:none; min-width:52px; border-radius:12px; border:none; background:var(--accent); color:#fff; font-size:15px; font-family:inherit; cursor:pointer; }
  .vc-card { border:1px solid var(--border); border-radius:16px; background:var(--surface); padding:14px; }
  .vc-title { font-weight:700; white-space:pre-wrap; word-break:break-word; line-height:1.6; }
</style>`);
document.body.insertAdjacentHTML('beforeend', `<div class="mm-overlay" id="vc">
  <div class="mm-head"><button type="button" aria-label="뒤로" data-vc="close">←</button><b>말로 하기</b><button type="button" aria-label="도움말" data-vc="help">?</button></div>
  <div class="mm-body">
    <div class="vc-bar"><button type="button" class="vc-go" data-vc="mic" aria-label="말하기">🎤</button><input id="vc-in" class="mm-in" placeholder="말하거나 여기에 적으세요" enterkeyhint="go"><button type="button" class="vc-go" data-vc="go">실행</button></div>
    <div id="vc-out"></div>
  </div></div>`);
document.querySelector('.home-search').insertAdjacentHTML('beforeend', '<button type="button" class="vc-mic-btn" data-vc="open" aria-label="말로 하기">🎤</button>');

let current = null;
function open() { $('vc-in').value = ''; help(); mmShow('vc'); }
function close() { mmHide('vc'); current = null; }
function listen() {
  if (bridge().startVoice) bridge().startVoice();
  else { $('vc-in').focus(); showToast('음성인식은 새 버전 앱에서 돼요. 글로 적어 주세요'); }
}
const HELP = ['01022223333으로 전화해줘', '엄마한테 늦는다고 문자 보내', '내일 아침 7시에 깨워줘', '3분 타이머', '노래모임에 홍길동 추가해줘', '홍길동 참석 처리', '마감 임박 누구야', '점심값 9000원 썼어', '이번 달 지출 얼마야', '내일 3시 치과 일정 추가', '오늘 일정 뭐야', '우유 사기 메모해줘', '가계부 열어줘', '카메라 켜줘', '날씨 검색해줘'];
function help() {
  current = null;
  $('vc-out').innerHTML = '<div class="mm-note">이렇게 말해 보세요. 눌러서 고쳐 써도 돼요. 내가 만든 메뉴는 이름을 넣어 말하면 돼요. (예: 장보기에 우유 추가)</div>' +
    HELP.map(h => `<button type="button" class="mm-app" data-vc="ex" data-v="${esc(h)}">"${esc(h)}"</button>`).join('');
}
function fieldHtml(x, i) {
  const id = 'vcf-' + i;
  if (x.type === 'check') return `<label class="tp-row" style="margin-top:8px"><input id="${id}" type="checkbox" ${x.value ? 'checked' : ''}> ${esc(x.label)}</label>`;
  const lab = `<div class="mm-lab">${esc(x.label)}</div>`;
  if (x.type === 'long') return lab + `<textarea id="${id}" class="mm-in" rows="3">${esc(x.value)}</textarea>`;
  if (x.type === 'select') return lab + `<select id="${id}" class="mm-in">${x.options.map(o => `<option ${o === x.value ? 'selected' : ''}>${esc(o)}</option>`).join('')}</select>`;
  return lab + `<input id="${id}" class="mm-in" type="${x.type === 'num' ? 'number' : x.type}" value="${esc(x.value)}">`;
}
function show(r) {
  if (r && r.kind === 'locked') return gate(r.tab, () => { mmShow('vc'); show(r.make()); });
  if (r && r.kind === 'run') { current = null; $('vc-out').innerHTML = ''; return r.fn(); }
  if (r && r.kind === 'help') return help();
  current = r;
  const out = $('vc-out');
  if (!r) return unknown();
  const body = r.kind === 'card' ? r.fields.map(fieldHtml).join('') + `<button type="button" class="mm-save" data-vc="ok">${esc(r.ok)}</button><button type="button" class="mm-del" data-vc="cancel">취소</button>`
    : r.kind === 'choices' ? r.list.map((c, i) => `<button type="button" class="mm-app" data-vc="pick" data-v="${i}">${esc(c.label)}</button>`).join('')
    : r.fn ? `<button type="button" class="mm-save" data-vc="ok">${esc(r.fnLabel)}</button>` : '';
  out.innerHTML = `<div class="vc-card"><div class="vc-title">${esc(r.label)}</div>${body}</div>`;
}
function unknown() {
  const text = clean($('vc-in').value), guess = matchTargets(bare(text) || text).slice(0, 3).map(x => x[1]);
  current = { kind: 'unknown', text, guess };
  $('vc-out').innerHTML = `<div class="vc-card"><div class="vc-title">"${esc(text)}"\n아직 모르는 말이에요. 어떻게 할까요?</div>
    ${guess.map((g, i) => `<button type="button" class="mm-app" data-vc="guess" data-v="${i}">👉 ${esc(g.label)} 열기</button>`).join('')}
    <button type="button" class="mm-app" data-vc="web">🔎 네이버에서 검색</button>
    <button type="button" class="mm-app" data-vc="memo">📝 메모로 저장</button>
    <div class="mm-lab">앞으로 이 말을 하면 열 곳 기억하기</div>
    <select id="vc-learn" class="mm-in"><option value="">고르기</option>${targets().map(x => `<option value="${esc(x.id)}">${esc(x.label)}</option>`).join('')}</select></div>`;
  $('vc-learn').onchange = e => {
    if (!e.target.value) return;
    const A = loadJson('pb-voice-alias', {}); A[sq(current.text)] = e.target.value;
    localStorage.setItem('pb-voice-alias', JSON.stringify(A));
    showToast('✅ 기억했어요'); show(interpret(current.text));
  };
}
function submit(text) { $('vc-in').value = text; show(interpret(text)); }

window.onVoiceResult = list => {
  const L = (list || []).filter(Boolean);
  if (!L.length) return;
  mmShow('vc');
  // 후보 문장 중 알아들을 수 있는 첫 번째를 사용
  let best = L[0];
  for (const s of L) { try { if (interpret(s)) { best = s; break; } } catch (e) {} }
  submit(best);
};
window.onVoiceUnavailable = () => { mmShow('vc'); showToast('이 폰에서 음성인식을 열 수 없어요. 글로 적어 주세요'); };

document.addEventListener('click', e => {
  const el = e.target.closest('[data-vc]'); if (!el) return;
  const a = el.dataset.vc, v = el.dataset.v;
  if (a === 'open') { open(); if (bridge().startVoice) listen(); }
  else if (a === 'close') close();
  else if (a === 'help') help();
  else if (a === 'mic') listen();
  else if (a === 'go') { if ($('vc-in').value.trim()) submit($('vc-in').value); }
  else if (a === 'ex') $('vc-in').value = v;
  else if (!current) return;
  else if (a === 'cancel') help();
  else if (a === 'pick') show(current.list[+v].result());
  else if (a === 'guess') current.guess[+v].go();
  else if (a === 'web') search(current.text);
  else if (a === 'memo') show(memoCard(current.text));
  else if (a === 'ok') {
    if (current.kind === 'answer') { current.fn(); return; }
    const values = {};
    current.fields.forEach((x, i) => { const n = $('vcf-' + i); values[x.k] = x.type === 'check' ? n.checked : n.value; });
    const msg = current.fn(values);
    if ($('vc').style.display === 'none') return;
    if (typeof msg !== 'string') return;
    // 성공하면 결과를 남기고, 아니면 고칠 수 있게 카드를 유지
    if (/(했어요|추가|기록|처리|보냈|맞췄|시작|저장| \d+$)/.test(msg) && !/(실패|확인해|입력해|이미|앱에서만|필요 없)/.test(msg)) { current = null; $('vc-out').innerHTML = `<div class="vc-card"><div class="vc-title">✅ ${esc(msg)}</div></div>`; }
    else showToast(msg);
  }
});
$('vc-in').addEventListener('keydown', e => { if (e.key === 'Enter' && !e.isComposing && e.target.value.trim()) submit(e.target.value); });

const baseBack = window.pbBack;
window.pbBack = function () {
  if (mmOpen('vc')) { close(); return true; }
  return baseBack();
};
window.PB_VOICE = { interpret, parseDate, parseTime, parseMoney };
})();
