/* =====================================================================
   PocketBon 메뉴 템플릿 모음
   - index.html 의 '메뉴 관리'(앱/웹/페이지/체크리스트) 위에 얹는 파일
   - 만든 내용은 기존과 똑같이 pb-menu-custom 에 저장되어 백업/복원에 포함됨
   - 템플릿을 늘리려면 아래 '목록'에 한 줄만 추가하면 됨
     (이미 쓰고 있는 템플릿의 id 와 항목 key 는 바꾸지 말 것)
   ===================================================================== */
(function () {
'use strict';

/* ---------- 항목(필드) 정의 도우미 ---------- */
const F = (type) => (key, label, opts) => ({ key, label, type, opts });
const tx = F('text'), ln = F('long'), nu = F('num'), mo = F('money'),
      dt = F('date'),   // 기록한 날 (오늘이 기본값)
      du = F('due'),    // 예정일 (D-day 표시)
      tm = F('time'), se = F('select'), ck = F('check'), st = F('star'), ur = F('url'), tl = F('tel');

/* ---------- 템플릿 목록 ---------- */
const CATS = ['전체', '게시판', '돈', '생활', '건강', '일·공부', '취미', '체크리스트', '페이지', '도구', '기본'];
const T = [];
const add = (cat, tpl, id, emoji, name, desc, icon, extra) => T.push(Object.assign({ cat, tpl, id, emoji, name, desc, icon }, extra || {}));

// 기본
add('기본', 'app',  'app',  '📱', '앱 바로가기', '설치된 앱 열기', 'star');
add('기본', 'web',  'web',  '🌐', '웹 바로가기', '주소 열기', 'world');
add('기본', 'page', 'page', '📄', '빈 페이지', '글·링크 안내', 'file');
add('기본', 'list', 'list', '✅', '빈 체크리스트', '할 일·장보기', 'check');
add('기본', 'rec',  'custom', '🧩', '직접 만들기', '입력 칸을 내가 정함', 'star');

// 게시판
[['board-free','💬','자유게시판','말머리·댓글·고정',['잡담','정보','후기']],
 ['board-notice','📢','공지사항','중요 글 상단 고정',['공지','안내','일정']],
 ['board-qna','❓','질문·답변','댓글로 답 달기',['질문','해결']],
 ['board-idea','💡','아이디어 노트','떠오른 생각 모으기',['아이디어','검토중','실행']],
 ['board-meeting','🗣️','회의록','회의 내용·결정 사항',['정기','수시']],
 ['board-family','👨‍👩‍👧','가족 게시판','전달 사항 남기기',['전달','부탁','일정']],
 ['board-club','🎵','모임 게시판','모임 소식·후기',['소식','후기','사진','회비']],
 ['board-scrap','📎','스크랩','좋은 글·링크 보관',['기사','영상','기타']],
 ['board-blank','🗒️','빈 게시판','말머리를 직접 정함',[]]
].forEach(b => add('게시판', 'board', b[0], b[1], b[2], b[3], 'board', { cats: b[4] }));

const rec = (cat, id, emoji, name, desc, icon, fields, o) => add(cat, 'rec', id, emoji, name, desc, icon, Object.assign({ fields }, o || {}));
const PAY = ['카드', '현금', '계좌이체', '간편결제'];

// 돈
rec('돈','money-book','💰','수입·지출','잔액 자동 계산','money',[se('type','구분',['지출','수입']),tx('title','내용'),mo('amt','금액'),se('cat','분류',['식비','교통','쇼핑','생활','의료','문화','급여','기타']),se('pay','결제',PAY),dt('date','날짜')],{sum:'amt',sign:['type','지출'],filter:'cat'});
rec('돈','allowance','🐷','용돈기입장','받은 돈·쓴 돈','money',[se('type','구분',['씀','받음']),tx('title','내용'),mo('amt','금액'),dt('date','날짜')],{sum:'amt',sign:['type','씀'],filter:'type'});
rec('돈','subscribe','🔁','구독·정기결제','매달 나가는 돈','money',[tx('title','서비스'),mo('amt','월 금액'),du('date','다음 결제일'),se('pay','결제',PAY),ck('stop','해지함')],{sum:'amt',done:'stop',sumLabel:'월 합계'});
rec('돈','bills','🧾','공과금','납부일·납부 여부','money',[se('title','종류',['전기','가스','수도','관리비','통신','인터넷','기타']),mo('amt','금액'),du('date','납부 기한'),ck('ok','납부 완료')],{sum:'amt',done:'ok',sumLabel:'남은 금액',filter:'title'});
rec('돈','event-money','💐','경조사비','주고받은 내역','gift',[tx('title','이름'),se('type','종류',['결혼','장례','돌잔치','생일','기타']),se('dir','구분',['냄','받음']),mo('amt','금액'),dt('date','날짜'),ln('memo','메모')],{sum:'amt',filter:'dir'});
rec('돈','lend','🤝','빌려준·빌린 돈','갚았는지 체크','money',[tx('title','상대'),se('type','구분',['빌려줌','빌림']),mo('amt','금액'),du('date','갚기로 한 날'),ck('ok','정산 완료'),ln('memo','메모')],{sum:'amt',done:'ok',sumLabel:'미정산',filter:'type'});
rec('돈','saving','🏦','저축 기록','모은 돈 합계','money',[tx('title','통장·목표'),mo('amt','입금액'),dt('date','날짜')],{sum:'amt'});
rec('돈','car-cost','🚗','차계부','주유·정비·보험','car',[se('title','항목',['주유','정비','세차','보험','세금','주차','통행료','기타']),mo('amt','금액'),nu('km','주행거리(km)'),dt('date','날짜'),ln('memo','메모')],{sum:'amt',filter:'title'});
rec('돈','dues','💳','모임 회비','납부 확인','money',[tx('title','이름'),se('month','월',['1월','2월','3월','4월','5월','6월','7월','8월','9월','10월','11월','12월']),mo('amt','금액'),ck('ok','냈음')],{sum:'amt',done:'ok',sumLabel:'미납액',filter:'month'});

// 생활
rec('생활','dday','📅','디데이','남은 날짜 세기','calendar',[tx('title','이름'),du('date','날짜'),ln('memo','메모')],{sortBy:'date'});
rec('생활','anniv','🎂','생일·기념일','매년 돌아오는 날','gift',[tx('title','이름'),du('date','날짜'),se('type','종류',['생일','기념일','제사','기타']),tx('gift','선물 아이디어')],{yearly:true,sortBy:'date',filter:'type'});
rec('생활','expiry','🥛','유통기한','냉장고 관리','calendar',[tx('title','품목'),du('date','유통기한'),se('place','위치',['냉장','냉동','실온','화장대','약상자']),nu('qty','수량'),ck('used','다 씀')],{sortBy:'date',done:'used',filter:'place'});
rec('생활','stock','📦','재고·비품','남은 수량 관리','file',[tx('title','품목'),nu('qty','수량'),tx('place','보관 위치'),ln('memo','메모')],{sum:'qty',sumLabel:'총 수량'});
rec('생활','coupon','🎟️','쿠폰·상품권','만료 전에 쓰기','gift',[tx('title','이름'),mo('amt','금액'),du('date','만료일'),tx('code','번호'),ck('used','사용함')],{sum:'amt',done:'used',sortBy:'date',sumLabel:'남은 금액'});
rec('생활','parcel','🚚','택배','송장·도착 확인','cart',[tx('title','물품'),tx('co','택배사'),tx('no','송장번호'),dt('date','주문일'),ck('ok','도착')],{done:'ok'});
rec('생활','warranty','🔧','보증서·AS','보증 만료 관리','file',[tx('title','제품'),dt('buy','구매일'),du('date','보증 만료'),mo('amt','구매가'),tl('tel','AS 전화'),ln('memo','메모')],{sortBy:'date'});
rec('생활','wish','🛍️','위시리스트','사고 싶은 것','heart',[tx('title','물건'),mo('amt','가격'),ur('url','링크'),st('star','원하는 정도'),ck('ok','샀음')],{sum:'amt',done:'ok',sumLabel:'남은 금액'});
rec('생활','present','🎁','선물 기록','주고받은 선물','gift',[tx('title','선물'),tx('who','상대'),se('dir','구분',['줌','받음']),mo('amt','가격'),dt('date','날짜')],{filter:'dir'});
rec('생활','contacts','📇','명함·연락처 메모','업체·기사님 번호','file',[tx('title','이름·업체'),tl('tel','전화'),se('type','분류',['업체','병원','기사님','친구','기타']),tx('addr','주소'),ln('memo','메모')],{filter:'type'});
rec('생활','pet','🐶','반려동물 기록','접종·병원·미용','heart',[se('type','종류',['접종','병원','미용','사료·간식','체중','기타']),tx('title','내용'),mo('amt','비용'),dt('date','날짜'),du('next','다음 예정일')],{sum:'amt',filter:'type'});
rec('생활','plant','🪴','식물 관리','물주기 일정','heart',[tx('title','식물'),dt('date','마지막 물 준 날'),du('next','다음 물 줄 날'),ln('memo','메모')],{sortBy:'next'});
rec('생활','clean','🧹','집안일','언제 했는지 기록','home',[tx('title','일'),tx('who','담당'),dt('date','한 날'),du('next','다음에 할 날')],{sortBy:'next'});
rec('생활','trip','✈️','여행 기록','다녀온 곳','world',[tx('title','여행지'),dt('date','출발일'),dt('end','돌아온 날'),mo('amt','경비'),st('star','만족도'),ln('memo','후기')],{sum:'amt'});

// 건강
rec('건강','workout','🏋️','운동 기록','종목·시간·횟수','bike',[tx('title','운동'),nu('min','시간(분)'),nu('set','세트'),nu('kg','중량(kg)'),dt('date','날짜')],{sum:'min',sumLabel:'총 시간(분)'});
rec('건강','walk','🚶','걷기·달리기','거리 누적','bike',[nu('km','거리(km)'),nu('min','시간(분)'),tx('title','코스'),dt('date','날짜')],{sum:'km',sumLabel:'총 거리(km)'});
rec('건강','weight','⚖️','체중 기록','변화 기록','heart',[nu('title','체중(kg)'),dt('date','날짜'),tx('memo','메모')]);
rec('건강','bp','🩺','혈압 기록','수축·이완·맥박','heart',[nu('title','수축기'),nu('low','이완기'),nu('pulse','맥박'),dt('date','날짜'),tm('time','시간')]);
rec('건강','sugar','🩸','혈당 기록','식전·식후','heart',[nu('title','혈당(mg/dL)'),se('when','언제',['공복','식전','식후','취침 전']),dt('date','날짜'),tm('time','시간')],{filter:'when'});
rec('건강','hospital','🏥','병원 기록','진료·다음 예약','heart',[tx('title','병원'),tx('why','진료 내용'),mo('amt','진료비'),dt('date','방문일'),du('next','다음 예약'),ln('memo','메모')],{sum:'amt'});
rec('건강','medicine','💊','복용 약','약 목록·남은 날','heart',[tx('title','약 이름'),tx('how','복용법'),du('date','다 먹는 날'),ck('ok','복용 끝')],{done:'ok',sortBy:'date'});
rec('건강','sleep','😴','수면 기록','잠든·일어난 시간','star',[dt('title','날짜'),tm('bed','잠든 시간'),tm('wake','일어난 시간'),st('star','개운함')]);

// 일·공부
rec('일·공부','project','📌','업무 진행','상태·마감 관리','check',[tx('title','할 일'),se('state','상태',['대기','진행','보류','완료']),du('date','마감일'),tx('who','담당'),ln('memo','메모')],{filter:'state',sortBy:'date'});
rec('일·공부','client','🤵','고객 관리','상담 내역','file',[tx('title','고객명'),tl('tel','전화'),se('state','상태',['문의','상담','계약','완료']),dt('date','최근 연락'),ln('memo','상담 내용')],{filter:'state'});
rec('일·공부','member','👥','회원 명단','모임·동호회','file',[tx('title','이름'),tl('tel','전화'),tx('role','역할·파트'),du('birth','생일'),ck('off','휴면')],{yearly:true,done:'off'});
rec('일·공부','worktime','🕘','근무 기록','출퇴근 시간','calendar',[dt('title','날짜'),tm('in','출근'),tm('out','퇴근'),nu('hour','근무 시간'),tx('memo','메모')],{sum:'hour',sumLabel:'총 근무 시간'});
rec('일·공부','parttime','💵','알바 급여','일당·급여 합계','money',[tx('title','근무처'),nu('hour','시간'),mo('amt','받을 금액'),dt('date','날짜'),ck('ok','입금됨')],{sum:'amt',done:'ok',sumLabel:'못 받은 금액'});
rec('일·공부','study','📚','공부 기록','공부 시간 누적','book',[tx('title','과목'),nu('min','시간(분)'),dt('date','날짜'),ln('memo','배운 것')],{sum:'min',sumLabel:'총 시간(분)'});
rec('일·공부','exam','📝','시험·과제','마감 D-day','check',[tx('title','이름'),tx('sub','과목'),du('date','날짜'),ck('ok','끝냄')],{done:'ok',sortBy:'date'});
rec('일·공부','word','🔤','단어장','단어·뜻·예문','book',[tx('title','단어'),tx('mean','뜻'),ln('ex','예문'),ck('ok','외움')],{done:'ok'});

// 취미·기록
rec('취미','diary','📔','일기','하루 기록','book',[tx('title','제목'),se('mood','기분',['😀 좋음','🙂 보통','😢 슬픔','😡 화남','😴 피곤']),ln('memo','내용'),dt('date','날짜')],{filter:'mood'});
rec('취미','thanks','🙏','감사 일기','감사한 일 세 가지','heart',[tx('title','첫 번째'),tx('two','두 번째'),tx('three','세 번째'),dt('date','날짜')]);
rec('취미','baby','🍼','육아 기록','수유·성장','heart',[se('type','종류',['수유','이유식','기저귀','수면','성장','기타']),tx('title','내용'),dt('date','날짜'),tm('time','시간')],{filter:'type'});
rec('취미','books','📖','독서 기록','별점·한 줄 평','book',[tx('title','책 제목'),tx('by','지은이'),se('state','상태',['읽고 싶음','읽는 중','다 읽음']),st('star','별점'),dt('date','날짜'),ln('memo','감상')],{filter:'state'});
rec('취미','movie','🎬','영화·드라마','본 작품 기록','star',[tx('title','제목'),se('type','종류',['영화','드라마','예능','애니','공연']),st('star','별점'),dt('date','본 날'),ln('memo','감상')],{filter:'type'});
rec('취미','food','🍜','맛집','가 본 곳·가고 싶은 곳','pin',[tx('title','가게 이름'),se('type','분류',['한식','중식','일식','양식','분식','카페','술집']),tx('addr','위치'),st('star','별점'),ck('ok','가 봤음'),ln('memo','메뉴·후기')],{filter:'type'});
rec('취미','recipe','🍳','레시피','재료·만드는 법','book',[tx('title','요리'),se('type','분류',['국·찌개','반찬','면·밥','간식','음료']),ln('ing','재료'),ln('memo','만드는 법'),ur('url','참고 링크')],{filter:'type'});
rec('취미','bucket','🌠','버킷리스트','이루고 싶은 것','star',[tx('title','하고 싶은 것'),du('date','목표일'),ck('ok','이뤘음'),ln('memo','메모')],{done:'ok'});
rec('취미','songs','🎤','애창곡','노래방 번호','music',[tx('title','제목'),tx('singer','가수'),tx('no','노래방 번호'),tx('key','키'),st('star','자신감')]);
rec('취미','game','🎮','게임 기록','플레이·점수','star',[tx('title','게임'),nu('score','점수'),se('state','상태',['하는 중','클리어','쉬는 중']),dt('date','날짜')],{filter:'state'});
rec('취미','links','🔗','링크 모음','자주 보는 주소','world',[tx('title','이름'),ur('url','주소'),se('type','분류',['업무','공부','쇼핑','취미','기타']),tx('memo','메모')],{filter:'type'});
rec('취미','faq','🙋','자주 묻는 질문','질문과 답 정리','file',[tx('title','질문'),ln('memo','답변')]);

// 체크리스트 (미리 채워진 항목)
const cl = (id, emoji, name, desc, items) => add('체크리스트', 'list', 'cl-' + id, emoji, name, desc, 'check', { items });
cl('shop','🛒','장보기','자주 사는 것',['계란','우유','두부','채소','과일','휴지']);
cl('travel','🧳','여행 짐','빠뜨리지 않게',['신분증·여권','충전기','세면도구','갈아입을 옷','상비약','우산']);
cl('camp','🏕️','캠핑 준비','장비 점검',['텐트','침낭','랜턴','버너·가스','아이스박스','쓰레기봉투']);
cl('move','🚛','이사','이사 전후 할 일',['전입신고','주소 변경','가스·전기 정산','인터넷 이전','폐기물 신고']);
cl('out','🚪','외출 전','나가기 전 확인',['가스 잠금','불 끄기','창문 닫기','지갑·열쇠','휴대폰']);
cl('morning','🌅','아침 루틴','하루 시작',['물 한 잔','스트레칭','아침 식사','일정 확인']);
cl('night','🌙','자기 전','하루 마무리',['알람 확인','내일 옷 준비','문단속','충전']);
cl('clean','🧽','대청소','구역별 청소',['주방','욕실','침실','거실','현관','냉장고']);
cl('car','🚙','장거리 운전 전','차량 점검',['타이어 공기압','엔진오일','워셔액','연료','면허증']);
cl('party','🎉','모임 준비','행사 진행',['장소 예약','인원 확인','회비 안내','음식·간식','준비물']);
cl('work','💼','출근 업무','매일 확인',['메일 확인','오늘 일정','우선순위 정하기','업무 보고']);
cl('emergency','🎒','비상 가방','재난 대비',['생수','비상식량','손전등','보조배터리','구급함','현금']);

// 페이지 (미리 채워진 글)
const pg = (id, emoji, name, desc, body) => add('페이지', 'page', 'pg-' + id, emoji, name, desc, 'file', { body });
pg('intro','🙋','소개 페이지','나·모임 소개','안녕하세요 👋\n\n■ 소개\n\n■ 하는 일\n\n■ 연락처\n\n■ 링크\nhttps://');
pg('guide','📘','이용 안내','규칙·안내문','■ 안내\n\n■ 이용 시간\n\n■ 지켜 주세요\n1. \n2. \n\n■ 문의');
pg('emergency','🆘','비상 연락처','급할 때 볼 것','■ 긴급 신고\n화재·구급 119\n범죄 112\n\n■ 가족\n\n■ 병원\n\n■ 내 혈액형·복용 약');
pg('home','🏠','우리 집 정보','비밀번호는 적지 말기','■ 주소\n\n■ 관리사무소\n\n■ 분리수거 요일\n\n■ 점검일');
pg('minutes','🗣️','회의록 양식','복사해서 쓰기','■ 일시\n■ 장소\n■ 참석\n\n■ 안건\n1. \n\n■ 결정 사항\n\n■ 다음 할 일 (담당 / 기한)');
pg('weekly','🗓️','주간 계획','요일별 정리','■ 이번 주 목표\n\n월\n화\n수\n목\n금\n토\n일\n\n■ 돌아보기');
pg('trip','🗺️','여행 일정표','날짜별 계획','■ 여행지\n■ 날짜\n■ 숙소\n\n[1일차]\n\n[2일차]\n\n[3일차]\n\n■ 예산');
pg('menu','🍽️','가격표·메뉴판','품목과 가격','■ 메뉴\n\n· 품목 ........ 0원\n· 품목 ........ 0원\n\n■ 영업 안내');

// 도구
const count = (id, emoji, name, desc, o) => add('도구', 'count', id, emoji, name, desc, 'check', o);
count('cnt','🔢','카운터','누를 때마다 +1', { goal: 0, daily: false });
count('water','💧','물 마시기','하루 8잔', { goal: 8, daily: true });
count('steps-set','💪','하루 100번','스쿼트·절 세기', { goal: 100, daily: true });
const habit = (id, emoji, name, desc, habits) => add('도구', 'habit', id, emoji, name, desc, 'calendar', { habits });
habit('habit','🌱','습관 트래커','7일 현황', []);
habit('habit-health','🏃','건강 습관','운동·물·수면', ['운동 30분', '물 8잔', '12시 전 취침']);
habit('habit-study','✏️','공부 습관','매일 조금씩', ['단어 20개', '책 10쪽', '복습']);
const pick = (id, emoji, name, desc, options) => add('도구', 'pick', id, emoji, name, desc, 'star', { options });
pick('pick-lunch','🍱','점심 뭐 먹지','하나 골라 주기', ['김치찌개', '국밥', '돈까스', '냉면', '비빔밥', '파스타']);
pick('pick-turn','🎯','당번 뽑기','이름 넣고 뽑기', []);
pick('pick-penalty','😆','벌칙 뽑기','모임 놀이', ['노래 한 곡', '커피 사기', '설거지', '통과']);
pick('pick-yesno','🎱','할까 말까','결정 못 할 때', ['하자', '말자', '내일 다시']);
pick('pick-blank','🎲','랜덤 뽑기','항목을 직접 입력', []);

const byId = id => T.find(x => x.id === id);

/* ---------- 아이콘·이름 추가 ---------- */
Object.assign(ICON_SET, {
  board: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M7 9h10M7 13h10M7 17h6"/>',
  money: '<circle cx="12" cy="12" r="9"/><path d="M7 9l2 6l3-5l3 5l2-6M6 12h12"/>',
  gift: '<rect x="3" y="8" width="18" height="4" rx="1"/><path d="M5 12v9h14v-9M12 8v13M12 8C8 8 7 3 10 3s2 5 2 5s-1-5 2-5s2 5-2 5"/>',
  calendar: '<rect x="4" y="5" width="16" height="16" rx="2"/><path d="M16 3v4M8 3v4M4 11h16"/>'
});
Object.assign(TPL_NAME, { board: '게시판', rec: '기록장', count: '카운터', habit: '습관', pick: '뽑기' });

/* ---------- 화면 ---------- */
document.head.insertAdjacentHTML('beforeend', `<style>
  .toast { z-index:400; }
  #tp-item { z-index:263; }
  .tp-shot { border:2px dashed var(--border); border-radius:18px; padding:12px; pointer-events:none; }
  .tp-make { position:sticky; bottom:-40px; padding:12px 0 40px; background:var(--bg); }
  .tp-chips { display:flex; gap:6px; overflow-x:auto; padding:2px 0 10px; }
  .tp-chip { flex:none; padding:7px 13px; border-radius:18px; border:1px solid var(--border); background:var(--surface); color:var(--text2); font-size:13px; font-family:inherit; cursor:pointer; }
  .tp-chip.sel { background:var(--accent); border-color:var(--accent); color:#fff; }
  .tp-card { display:block; width:100%; text-align:left; padding:13px 14px; margin-bottom:8px; border-radius:14px; border:1px solid var(--border); background:var(--surface); color:var(--text); font-family:inherit; font-size:15px; cursor:pointer; word-break:break-word; }
  .tp-card b { display:block; } .tp-card small { display:block; margin-top:4px; color:var(--text2); font-size:12px; line-height:1.5; }
  .tp-card.done { opacity:.5; } .tp-card.done b { text-decoration:line-through; }
  .tp-badge { float:right; margin-left:8px; font-size:12px; font-weight:700; color:var(--accent); }
  .tp-badge.late { color:var(--danger); }
  .tp-sum { display:flex; justify-content:space-between; padding:14px; margin-bottom:10px; border-radius:14px; background:var(--surface2); font-size:14px; }
  .tp-big { display:block; width:200px; height:200px; margin:24px auto; border-radius:50%; border:4px solid var(--accent); background:var(--surface); color:var(--text); font-size:56px; font-weight:800; cursor:pointer; font-family:inherit; }
  .tp-result { text-align:center; font-size:30px; font-weight:800; min-height:90px; padding:28px 0; word-break:break-word; }
  .tp-row { display:flex; gap:8px; align-items:center; margin-bottom:8px; }
  .tp-row .mm-in { margin:0; }
  .tp-dots { display:flex; gap:5px; margin-top:8px; }
  .tp-dot { width:26px; height:26px; border-radius:8px; border:1px solid var(--border); font-size:11px; display:flex; align-items:center; justify-content:center; color:var(--text2); cursor:pointer; }
  .tp-dot.on { background:var(--accent); border-color:var(--accent); color:#fff; }
  .tp-read { white-space:pre-wrap; word-break:break-word; line-height:1.7; margin:14px 0; }
  .tp-read a { color:var(--accent); text-decoration:underline; }
</style>`);
document.getElementById('custom-view').insertAdjacentHTML('afterend',
  '<div class="mm-overlay" id="tp-item"><div class="mm-head"><button type="button" aria-label="뒤로" data-act="close">←</button><b id="tp-title"></b></div><div class="mm-body" id="tp-body"></div></div>');

const esc = mmEsc;
const uid = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 6);
const $ = id => document.getElementById(id);
const cur = () => menuCustom.find(x => x.id === cvId);
const pad = n => String(n).padStart(2, '0');
const ymd = d => d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
const today = () => ymd(new Date());
const won = n => Number(n || 0).toLocaleString('ko-KR');
const parseDay = s => { const [y, m, d] = s.split('-').map(Number); return new Date(y, m - 1, d); };
function dday(s, yearly) {
  if (!s) return null;
  const t = parseDay(today()); let d = parseDay(s);
  if (yearly) {
    const m = d.getMonth(), day = d.getDate();
    const inYear = y => { const x = new Date(y, m, day); return x.getMonth() === m ? x : new Date(y, m + 1, 0); };  // 2/29 → 2/28
    d = inYear(t.getFullYear()); if (d < t) d = inYear(t.getFullYear() + 1);
  }
  return Math.round((d - t) / 86400000);
}
const ddayText = n => n === 0 ? 'D-DAY' : n > 0 ? 'D-' + n : 'D+' + (-n);

/* 저장 공간이 가득 차도 앱이 멈추지 않게 */
const baseSaveMenu = saveMenu;
window.saveMenu = function () {
  try { baseSaveMenu(); return true; }
  catch (e) { showToast('❌ 저장 공간이 부족해요. 오래된 내용을 지워 주세요'); return false; }
};

/* ---------- 템플릿 고르기 ---------- */
let pickCat = '전체', pickQ = '';
window.openTplPicker = function () {
  meStage = 'tpl';
  setEditor('템플릿 고르기', `<input id="tp-q" class="mm-in" placeholder="템플릿 ${T.length}개 검색" value="${esc(pickQ)}">
    <div class="tp-chips">${CATS.map(c => `<button type="button" class="tp-chip ${c === pickCat ? 'sel' : ''}" data-act="cat" data-v="${c}">${c}</button>`).join('')}</div>
    <div class="mm-tpl" id="tp-grid"></div>`);
  $('tp-q').oninput = e => { pickQ = e.target.value; drawPicker(); };
  drawPicker();
  mmShow('menu-edit');
};
function drawPicker() {
  const q = pickQ.trim().toLowerCase();
  const L = T.filter(t => (pickCat === '전체' || t.cat === pickCat) && (!q || (t.name + t.desc + t.cat).toLowerCase().includes(q)));
  $('tp-grid').innerHTML = L.map(t => `<button type="button" class="mm-tpl-card" data-act="use" data-v="${t.id}"><span>${t.emoji}</span><b>${t.name}</b><small>${t.desc}</small></button>`).join('') || '<div class="mm-note">찾는 템플릿이 없어요. "직접 만들기"를 써 보세요.</div>';
}

function newData(p) {
  const data = {};
  if (p.tpl === 'page') data.body = p.body || '';
  if (p.tpl === 'list') data.items = (p.items || []).map(t => ({ t, d: false }));
  if (p.tpl === 'board') { data.cats = (p.cats || []).slice(); data.posts = []; }
  if (p.tpl === 'rec') { data.preset = p.id; data.items = []; if (p.id === 'custom') data.fields = [{ key: 'title', label: '제목', type: 'text' }]; }
  if (p.tpl === 'count') { data.goal = p.goal; data.daily = p.daily; data.log = {}; data.n = 0; }
  if (p.tpl === 'habit') { data.habits = p.habits.map(t => ({ id: uid(), t })); data.done = {}; }
  if (p.tpl === 'pick') data.options = p.options.slice();
  return data;
}
function startTemplate(id) {
  const p = byId(id); if (!p) return;
  const data = newData(p);
  const named = !['app', 'web', 'page', 'list', 'custom', 'board-blank', 'cnt', 'pick-blank'].includes(p.id);
  meIconCat = null;
  meDraft = { id: '', tpl: p.tpl, name: named ? p.name : '', icon: p.icon, data };
  renderEditor(); mmShow('menu-edit');
}

/* ---------- 미리보기: 예시 데이터를 넣은 실제 화면 + 구성 설명 ---------- */
function sampleData(p) {
  const d = newData(p), day = n => { const x = new Date(); x.setDate(x.getDate() + n); return ymd(x); };
  if (p.tpl === 'list') { if (!d.items.length) d.items = ['첫 번째 항목', '두 번째 항목', '세 번째 항목'].map(t => ({ t, d: false })); d.items[0].d = true; }
  if (p.tpl === 'page' && !d.body) d.body = '여기에 안내 글을 적어요.\n\n주소는 눌러서 열 수 있어요.\nhttps://example.com';
  if (p.tpl === 'board') d.posts = [['첫 번째 글 (상단 고정)', 0, true, 2], ['두 번째 글', 1, false, 0], ['세 번째 글', 2, false, 1]].map(([title, i, pin, n]) =>
    ({ id: 's' + i, title, body: '', pin, at: Date.now() - i * 86400000, cat: d.cats.length ? d.cats[i % d.cats.length] : '', comments: Array(n).fill({ t: '', at: 0 }) }));
  if (p.tpl === 'rec') d.items = [1, 2, 3].map(i => {
    const v = {};
    (d.fields || p.fields).forEach(f => {
      v[f.key] = ({ text: f.label + ' 예시 ' + i, long: f.label + ' 예시', num: String(10 * i), money: String(10000 * i), date: day(1 - i), due: day(i * 5 - 3),
        time: '0' + (6 + i) + ':00', select: (f.opts || [])[(i - 1) % (f.opts || [1]).length], check: i === 3, star: String(6 - i), url: 'https://example.com', tel: '010-0000-000' + i })[f.type];
    });
    return { id: 's' + i, at: i, v };
  });
  if (p.tpl === 'count') { d.n = 3; d.log = { [day(0)]: 3, [day(-1)]: 5 }; }
  if (p.tpl === 'habit') {
    if (!d.habits.length) d.habits = ['습관 예시 1', '습관 예시 2'].map((t, i) => ({ id: 's' + i, t }));
    d.habits.forEach((h, i) => [0, -1, -3].slice(i % 2).forEach(n => (d.done[day(n)] = d.done[day(n)] || []).push(h.id)));
  }
  if (p.tpl === 'pick' && !d.options.length) d.options = ['항목 1', '항목 2', '항목 3'];
  return d;
}
/* 실제 메뉴 화면을 잠깐 그려서 복사해 온다 (저장하지 않음) */
function snapshot(p) {
  const keep = { cvId, view, viewId, rolled, html: $('cv-body').innerHTML, title: $('cv-title').textContent };
  const temp = { id: '__preview', tpl: p.tpl, name: p.name, icon: p.icon, data: sampleData(p) };
  let box;
  menuCustom.push(temp);
  try {
    cvId = temp.id; renderCustomView();
    box = $('cv-body').cloneNode(true);
  } finally {
    menuCustom.splice(menuCustom.indexOf(temp), 1);
    ({ cvId, view, viewId, rolled } = keep);
    $('cv-body').innerHTML = keep.html; $('cv-title').textContent = keep.title;
  }
  box.querySelectorAll('*').forEach(e => ['id', 'data-act', 'onclick', 'onkeydown'].forEach(a => e.removeAttribute(a)));
  return box.innerHTML;
}
function facts(p) {
  if (p.tpl === 'app') return ['설치된 앱을 하나 골라 홈에서 바로 열어요'];
  if (p.tpl === 'web') return ['정한 웹 주소를 홈에서 바로 열어요'];
  if (p.tpl === 'page') return ['글을 자유롭게 고쳐 쓸 수 있어요', '주소는 눌러서 열려요'];
  if (p.tpl === 'list') return ['항목 추가·체크·삭제', '완료한 항목 한 번에 지우기'];
  if (p.tpl === 'board') return ['글쓰기·수정·삭제', '댓글, 상단 고정, 검색', p.cats.length ? '말머리: ' + p.cats.join(', ') : '말머리는 만들 때 직접 정해요'];
  if (p.tpl === 'count') return ['동그라미를 누르면 +1', p.goal ? '목표 ' + p.goal + ' (바꿀 수 있어요)' : '목표를 정할 수 있어요', p.daily ? '매일 0부터 새로 시작' : '숫자가 계속 쌓여요'];
  if (p.tpl === 'habit') return ['습관 추가·삭제', '최근 7일 체크 현황'];
  if (p.tpl === 'pick') return ['항목 추가·삭제', '뽑기를 누르면 하나를 골라 줘요'];
  if (p.id === 'custom') return ['입력 칸의 이름과 종류를 직접 정해요', Object.values(TYPE_NAME).join(', ')];
  const has = k => p.fields.find(f => f.key === k);
  return ['입력 칸: ' + p.fields.map(f => f.label + ' (' + TYPE_NAME[f.type] + ')').join(', '),
    p.sum ? '위쪽에 ' + (p.sumLabel || (p.sign ? '잔액' : '합계')) + ' 자동 계산' : '',
    p.filter ? has(p.filter).label + '별로 골라 보기' : '',
    p.fields.some(f => f.type === 'due') ? '남은 날짜(D-day) 표시' : '',
    p.done ? '"' + has(p.done).label + '" 체크한 기록은 아래로 내려가요' : '',
    '검색, 수정, 삭제'].filter(Boolean);
}
let pickScroll = 0;
function previewTemplate(id) {
  const p = byId(id); if (!p) return;
  pickScroll = $('me-body').scrollTop;
  meStage = 'preview';
  const shot = ['app', 'web'].includes(p.tpl) ? '' : `<div class="mm-lab">완성 화면 (예시 데이터)</div><div class="tp-shot" inert>${snapshot(p)}</div>`;
  setEditor(p.emoji + ' ' + p.name, `${shot}<div class="mm-lab">구성</div>${facts(p).map(t => `<div class="cv-item">${esc(t)}</div>`).join('')}
    <div class="tp-make"><button type="button" class="mm-save" style="margin:0" data-act="make" data-v="${p.id}">이 템플릿으로 만들기</button></div>`);
}
const baseEditorBack = editorBack;
window.editorBack = function () {
  if (meStage === 'preview') { openTplPicker(); $('me-body').scrollTop = pickScroll; return; }
  baseEditorBack();
};

/* ---------- 메뉴 설정 화면 (템플릿별 추가 설정) ---------- */
const TYPE_NAME = { text: '한 줄 글', long: '긴 글', num: '숫자', money: '금액', date: '날짜', due: '예정일(D-day)', time: '시간', select: '선택', check: '체크', star: '별점', url: '웹 주소', tel: '전화번호' };
const baseRenderEditor = renderEditor;
window.renderEditor = function () {
  baseRenderEditor();
  const d = meDraft, save = document.querySelector('#me-body .mm-save');
  let h = '';
  if (d.tpl === 'board') h = `<div class="mm-lab">말머리 (쉼표로 구분, 비워도 돼요)</div><input id="tp-cats" class="mm-in" value="${esc((d.data.cats || []).join(', '))}">`;
  if (d.tpl === 'count') h = `<div class="mm-lab">목표 (0이면 없음)</div><input id="tp-goal" class="mm-in" type="number" min="0" value="${esc(d.data.goal || 0)}">
    <label class="tp-row"><input id="tp-daily" type="checkbox" ${d.data.daily ? 'checked' : ''}> 매일 0부터 다시 세기</label>`;
  if (d.tpl === 'rec' && d.data.fields) h = `<div class="mm-lab">입력 칸 (첫 칸이 목록의 제목)</div>` + d.data.fields.map((f, i) => `
    <div class="tp-row tp-fld"><input class="mm-in" data-f="label" maxlength="15" placeholder="칸 이름" value="${esc(f.label)}">
      <select class="mm-in" data-f="type" style="width:44%">${Object.entries(TYPE_NAME).map(([k, v]) => `<option value="${k}" ${f.type === k ? 'selected' : ''}>${v}</option>`).join('')}</select>
      <button type="button" class="mm-btn" data-act="fdel" data-v="${i}" aria-label="칸 삭제">✕</button></div>
    <input class="mm-in tp-opt" data-i="${i}" placeholder="선택 항목 (쉼표로 구분)" value="${esc((f.opts || []).join(', '))}" style="display:${f.type === 'select' ? 'block' : 'none'}">`).join('') +
    '<button type="button" class="mm-del" data-act="fadd">+ 입력 칸 추가</button>';
  save.insertAdjacentHTML('beforebegin', h);
  document.querySelectorAll('.tp-fld select').forEach((s, i) => s.onchange = () => { document.querySelector(`.tp-opt[data-i="${i}"]`).style.display = s.value === 'select' ? 'block' : 'none'; });
};
const split = s => s.split(',').map(x => x.trim()).filter(Boolean);
const baseSync = meSyncDraft;
window.meSyncDraft = function () {
  baseSync();
  const d = meDraft;
  if ($('tp-cats')) d.data.cats = split($('tp-cats').value);
  if ($('tp-goal')) d.data.goal = Math.max(0, parseInt($('tp-goal').value, 10) || 0);
  if ($('tp-daily')) d.data.daily = $('tp-daily').checked;
  const rows = document.querySelectorAll('#me-body .tp-fld');
  if (rows.length) rows.forEach((r, i) => {
    const f = d.data.fields[i];
    f.label = r.querySelector('[data-f=label]').value;
    f.type = r.querySelector('[data-f=type]').value;
    f.opts = split(document.querySelector(`.tp-opt[data-i="${i}"]`).value);
  });
};
const baseSave = meSave;
window.meSave = function () {
  meSyncDraft();
  const fs = meDraft.data && meDraft.data.fields;
  if (fs) {
    if (!fs.length || fs.some(f => !f.label.trim())) { showToast('입력 칸 이름을 채워 주세요'); return; }
    if (fs.some(f => f.type === 'select' && !(f.opts || []).length)) { showToast('선택 항목을 적어 주세요'); return; }
  }
  baseSave();
};

/* ---------- 설정(스키마) 읽기 ---------- */
function schema(c) {
  if (c.data.fields) {
    const fs = c.data.fields, of = t => fs.find(f => f.type === t);
    const money = of('money'), sel = of('select'), due = of('due'), chk = of('check');
    return { fields: fs, sum: money && money.key, filter: sel && sel.key, done: chk && chk.key, sortBy: due && due.key };
  }
  return byId(c.data.preset) || { fields: [{ key: 'title', label: '제목', type: 'text' }] };
}
function show(f, v) {
  if (v == null || v === '' || v === false) return '';
  if (f.type === 'money') return won(v) + '원';
  if (f.type === 'star') return '★'.repeat(+v) + '☆'.repeat(5 - v);
  if (f.type === 'check') return '✔ ' + f.label;
  return String(v);
}

/* ---------- 메뉴 본문 ---------- */
let view = { q: '', filter: '' }, viewId = null, rolled = '';
const baseRenderCV = renderCustomView;
window.renderCustomView = function () {
  const c = cur();
  if (!c || !['board', 'rec', 'count', 'habit', 'pick'].includes(c.tpl)) { baseRenderCV(); return; }
  if (viewId !== c.id) { view = { q: '', filter: '' }; viewId = c.id; rolled = ''; }
  $('cv-title').textContent = c.name;
  ({ board: drawBoard, rec: drawRec, count: drawCount, habit: drawHabit, pick: drawPick })[c.tpl](c);
};
const chips = list => `<div class="tp-chips">${['', ...list].map(v => `<button type="button" class="tp-chip ${view.filter === v ? 'sel' : ''}" data-act="filter" data-v="${esc(v)}">${v ? esc(v) : '전체'}</button>`).join('')}</div>`;
function frame(addLabel, filters, draw) {
  $('cv-body').innerHTML = `<button type="button" class="mm-save" style="margin:0 0 10px" data-act="new">${addLabel}</button>
    <input id="tp-s" class="mm-in" placeholder="검색" value="${esc(view.q)}">${filters.length ? chips(filters) : ''}<div id="tp-list"></div>`;
  $('tp-s').oninput = e => { view.q = e.target.value; draw(); };
  draw();
}

/* 기록장 */
function drawRec(c) {
  const s = schema(c), ff = s.fields.find(f => f.key === s.filter);
  let opts = ff ? (ff.opts || []) : [];
  if (view.filter && !opts.includes(view.filter)) view.filter = '';
  frame('+ 새 기록', opts, () => {
    const q = view.q.trim().toLowerCase();
    const dueKey = s.fields.some(f => f.key === s.sortBy) ? s.sortBy : null;
    const dateF = s.fields.find(f => f.type === 'date');
    let L = (c.data.items || []).filter(it => (!view.filter || it.v[s.filter] === view.filter) &&
      (!q || s.fields.some(f => String(it.v[f.key] || '').toLowerCase().includes(q))));
    const rank = it => { const n = dday(it.v[dueKey], s.yearly); return n == null ? 1e9 : n < 0 ? 1e6 - n : n; };
    L = L.slice().sort((a, b) => (s.done ? !!a.v[s.done] - !!b.v[s.done] : 0) ||
      (dueKey ? rank(a) - rank(b) : dateF ? String(b.v[dateF.key] || '').localeCompare(String(a.v[dateF.key] || '')) : 0) || b.at - a.at);
    let total = 0;
    if (s.sum) L.forEach(it => {
      if (s.done && it.v[s.done]) return;
      const n = Number(it.v[s.sum]) || 0;
      total += s.sign && it.v[s.sign[0]] === s.sign[1] ? -n : n;
    });
    const money = (s.fields.find(f => f.key === s.sum) || {}).type === 'money';
    const head = `<div class="tp-sum"><span>${L.length}건</span>${s.sum ? `<b>${s.sumLabel || (s.sign ? '잔액' : '합계')} ${won(Math.round(total * 100) / 100)}${money ? '원' : ''}</b>` : ''}</div>`;
    $('tp-list').innerHTML = (c.data.items || []).length ? head + L.map(it => {
      const first = s.fields.find(f => f.key === 'title') || s.fields[0];
      const head1 = show(first, it.v[first.key]);
      const sub = s.fields.filter(f => f !== first).map(f => {
        const t = show(f, it.v[f.key]); if (!t) return '';
        return ['check', 'money', 'star', 'select'].includes(f.type) ? esc(t) : esc(f.label) + ' ' + esc(t.length > 60 ? t.slice(0, 60) + '…' : t);
      }).filter(Boolean).join(' · ');
      const due = s.fields.find(f => f.type === 'due' && it.v[f.key]);
      const n = due && !(s.done && it.v[s.done]) ? dday(it.v[due.key], s.yearly) : null;
      return `<button type="button" class="tp-card ${s.done && it.v[s.done] ? 'done' : ''}" data-act="open" data-v="${esc(it.id)}">
        ${n == null ? '' : `<span class="tp-badge ${n < 0 ? 'late' : ''}">${ddayText(n)}</span>`}<b>${head1 ? (first.type === 'num' ? esc(first.label) + ' ' : '') + esc(head1) : '(제목 없음)'}</b><small>${sub}</small></button>`;
    }).join('') : '<div class="mm-note">아직 기록이 없어요. "+ 새 기록"을 눌러 보세요.</div>';
  });
}

let editId = null, draftStar = {};
function openSub(title, html) { $('tp-title').textContent = title; $('tp-body').innerHTML = html; $('tp-body').scrollTop = 0; mmShow('tp-item'); }
function closeSub() { mmHide('tp-item'); editId = null; }

function inputFor(f, v) {
  const id = 'tpf-' + f.key;
  const input = (type, extra) => `<input id="${esc(id)}" class="mm-in" type="${type}" ${extra || ''} value="${esc(v == null ? '' : v)}">`;
  switch (f.type) {
    case 'long': return `<textarea id="${esc(id)}" class="mm-in" rows="5">${esc(v || '')}</textarea>`;
    case 'num': case 'money': return input('number', 'inputmode="decimal" step="any"');
    case 'date': case 'due': return input('date');
    case 'time': return input('time');
    case 'url': return input('url', 'placeholder="https://"');
    case 'tel': return input('tel');
    case 'check': return `<label class="tp-row"><input id="${esc(id)}" type="checkbox" ${v ? 'checked' : ''}> ${esc(f.label)}</label>`;
    case 'select': case 'star': {
      const opts = f.type === 'star' ? [['', '없음'], ...[1, 2, 3, 4, 5].map(n => [String(n), '★'.repeat(n)])] : (f.opts || []).map(o => [o, o]);
      if (v && !opts.some(o => o[0] === String(v))) opts.push([v, v]);
      return `<select id="${esc(id)}" class="mm-in">${opts.map(o => `<option value="${esc(o[0])}" ${String(v || '') === o[0] ? 'selected' : ''}>${esc(o[1])}</option>`).join('')}</select>`;
    }
    default: return input('text');
  }
}
function openRecForm(id) {
  const c = cur(), s = schema(c), it = (c.data.items || []).find(x => x.id === id);
  editId = it ? it.id : null;
  const links = !it ? '' : s.fields.map(f => {
    const v = it.v[f.key]; if (!v) return '';
    if (f.type === 'url') return `<button type="button" class="mm-del" data-act="link" data-v="${esc(v)}">🔗 ${esc(f.label)} 열기</button>`;
    if (f.type === 'tel') return `<a class="mm-del" style="text-align:center;text-decoration:none" href="tel:${esc(String(v).replace(/[^0-9+*#]/g, ''))}">📞 ${esc(v)} 전화 걸기</a>`;
    return '';
  }).join('');
  openSub(it ? '기록 수정' : '새 기록', s.fields.map(f => {
    const v = it ? it.v[f.key] : f.type === 'date' ? today() : f.type === 'select' ? (f.opts || [])[0] : '';
    return (f.type === 'check' ? '' : `<div class="mm-lab">${esc(f.label)}</div>`) + inputFor(f, v);
  }).join('') + `<button type="button" class="mm-save" data-act="rsave">저장</button>${links}${it ? '<button type="button" class="mm-del" data-act="rdel">삭제</button>' : ''}`);
}
function saveRec() {
  const c = cur(), s = schema(c), v = {};
  s.fields.forEach(f => {
    const el = $('tpf-' + f.key); if (!el) return;
    v[f.key] = f.type === 'check' ? el.checked : el.value.trim();
    if (f.type === 'url' && v[f.key] && !/^https?:\/\//i.test(v[f.key])) v[f.key] = 'https://' + v[f.key];
  });
  if (!s.fields.some(f => !['date', 'select', 'check'].includes(f.type) && v[f.key]) && !(s.fields[0].type === 'date' && v[s.fields[0].key])) { showToast('내용을 입력해 주세요'); return; }
  const items = c.data.items = c.data.items || [];
  const old = items.find(x => x.id === editId);
  if (old) old.v = Object.assign({}, old.v, v); else items.push({ id: uid(), at: Date.now(), v });
  if (saveMenu()) { closeSub(); renderCustomView(); }
}

/* 게시판 */
const when = at => { const d = new Date(at); return ymd(d) === today() ? pad(d.getHours()) + ':' + pad(d.getMinutes()) : ymd(d).slice(2).replace(/-/g, '.'); };
function drawBoard(c) {
  const cats = c.data.cats || [];
  if (view.filter && !cats.includes(view.filter)) view.filter = '';
  frame('✏️ 글쓰기', cats, () => {
    const q = view.q.trim().toLowerCase();
    const L = (c.data.posts || []).filter(p => (!view.filter || p.cat === view.filter) && (!q || (p.title + '\n' + p.body).toLowerCase().includes(q)))
      .sort((a, b) => !!b.pin - !!a.pin || b.at - a.at);
    $('tp-list').innerHTML = L.map(p => `<button type="button" class="tp-card" data-act="read" data-v="${esc(p.id)}">
      <b>${p.pin ? '📌 ' : ''}${p.cat ? `[${esc(p.cat)}] ` : ''}${esc(p.title)}${p.comments.length ? ` <span style="color:var(--accent)">[${p.comments.length}]</span>` : ''}</b>
      <small>${when(p.at)}</small></button>`).join('') || `<div class="mm-note">${(c.data.posts || []).length ? '찾는 글이 없어요.' : '첫 글을 남겨 보세요.'}</div>`;
  });
}
const post = () => (cur().data.posts || []).find(p => p.id === editId);
function readPost(id) {
  editId = id; const p = post(); if (!p) return;
  openSub(cur().name, `<h3 style="word-break:break-word">${p.cat ? `[${esc(p.cat)}] ` : ''}${esc(p.title)}</h3>
    <div class="mm-note">${when(p.at)}${p.edited ? ' · 수정됨' : ''}</div>
    <div class="tp-read">${linkify(p.body)}</div>
    <div class="tp-row"><button type="button" class="tp-chip" data-act="pin">${p.pin ? '고정 해제' : '📌 상단 고정'}</button>
      <button type="button" class="tp-chip" data-act="pedit">수정</button><button type="button" class="tp-chip" data-act="pdel" style="color:var(--danger)">삭제</button></div>
    <div class="mm-lab">댓글 ${p.comments.length}</div>
    ${p.comments.map((m, i) => `<div class="cv-item"><span class="cv-tx" style="cursor:auto;white-space:pre-wrap">${esc(m.t)}<small style="display:block;color:var(--text2);font-size:11px">${when(m.at)}</small></span><button type="button" class="mm-btn" data-act="cdel" data-v="${i}" aria-label="댓글 삭제">✕</button></div>`).join('')}
    <div class="tp-row" style="margin-top:10px"><input id="tp-c" class="mm-in" placeholder="댓글 달기"><button type="button" class="tp-chip sel" data-act="cadd">등록</button></div>`);
}
function writePost(p) {
  const cats = cur().data.cats || [];
  editId = p ? p.id : null;
  const list = p && p.cat && !cats.includes(p.cat) ? [...cats, p.cat] : cats;
  openSub(p ? '글 수정' : '글쓰기', `${list.length ? `<select id="tp-pc" class="mm-in">${list.map(x => `<option ${(p ? p.cat : view.filter) === x ? 'selected' : ''}>${esc(x)}</option>`).join('')}</select>` : ''}
    <input id="tp-pt" class="mm-in" maxlength="80" placeholder="제목" value="${esc(p ? p.title : '')}">
    <textarea id="tp-pb" class="mm-in" rows="12" placeholder="내용">${esc(p ? p.body : '')}</textarea>
    <button type="button" class="mm-save" data-act="psave">등록</button>`);
}
function savePost() {
  const c = cur(), title = $('tp-pt').value.trim(), body = $('tp-pb').value.trim();
  if (!title) { showToast('제목을 입력해 주세요'); return; }
  const posts = c.data.posts = c.data.posts || [];
  const data = { title, body, cat: $('tp-pc') ? $('tp-pc').value : '' };
  let p = post();
  if (p) Object.assign(p, data, { edited: true });
  else posts.push(p = Object.assign({ id: uid(), at: Date.now(), pin: false, comments: [] }, data));
  if (saveMenu()) { renderCustomView(); readPost(p.id); }
}

/* 카운터 */
function drawCount(c) {
  const d = c.data, n = d.daily ? (d.log[today()] || 0) : (d.n || 0);
  const past = d.daily ? Object.keys(d.log).filter(k => k !== today()).sort().reverse().slice(0, 14) : [];
  $('cv-body').innerHTML = `<button type="button" class="tp-big" data-act="inc" data-v="1" aria-label="1 더하기">${n}</button>
    <div class="mm-note" style="text-align:center">${d.goal ? (n >= d.goal ? '🎉 목표 달성! ' : `목표까지 ${d.goal - n} · `) + `목표 ${d.goal}` : '동그라미를 누르면 +1'}${d.daily ? ' · 매일 새로 시작' : ''}</div>
    <div class="tp-row" style="justify-content:center"><button type="button" class="tp-chip" data-act="inc" data-v="-1">-1</button><button type="button" class="tp-chip" data-act="reset">0으로</button></div>
    ${past.length ? '<div class="mm-lab">지난 기록</div>' + past.map(k => `<div class="cv-item"><span class="cv-tx">${esc(k)}</span><b>${d.log[k]}</b></div>`).join('') : ''}`;
}
function bump(by) {
  const d = cur().data;
  if (d.daily) { const k = today(); d.log[k] = Math.max(0, (d.log[k] || 0) + by); if (by === 0) d.log[k] = 0; }
  else d.n = by === 0 ? 0 : Math.max(0, (d.n || 0) + by);
  saveMenu(); renderCustomView();
}

/* 습관 */
function drawHabit(c) {
  const d = c.data, days = [];
  for (let i = 6; i >= 0; i--) { const x = new Date(); x.setDate(x.getDate() - i); days.push(x); }
  const todayDone = d.habits.filter(h => (d.done[today()] || []).includes(h.id)).length;
  $('cv-body').innerHTML = `<div class="tp-row"><input id="tp-new" class="mm-in" maxlength="30" placeholder="습관 추가"><button type="button" class="tp-chip sel" data-act="hadd">추가</button></div>
    ${d.habits.length ? `<div class="tp-sum"><span>오늘</span><b>${todayDone} / ${d.habits.length}</b></div>` : '<div class="mm-note">매일 하고 싶은 일을 추가해 보세요. 날짜 칸을 누르면 체크돼요.</div>'}
    ${d.habits.map(h => `<div class="tp-card" style="cursor:default"><button type="button" class="mm-btn tp-badge" data-act="hdel" data-v="${esc(h.id)}" aria-label="삭제">✕</button><b>${esc(h.t)}</b>
      <div class="tp-dots">${days.map(x => { const k = ymd(x); return `<span class="tp-dot ${(d.done[k] || []).includes(h.id) ? 'on' : ''}" role="checkbox" aria-label="${esc(h.t)} ${k}" data-act="htog" data-v="${esc(h.id)}" data-d="${k}">${x.getDate()}</span>`; }).join('')}</div></div>`).join('')}`;
}

/* 뽑기 */
function drawPick(c) {
  const o = c.data.options;
  $('cv-body').innerHTML = `<div class="tp-result" id="tp-r">${rolled ? esc(rolled) : '🎲'}</div>
    <button type="button" class="mm-save" style="margin:0 0 16px" data-act="roll">뽑기</button>
    <div class="tp-row"><input id="tp-new" class="mm-in" maxlength="30" placeholder="항목 추가"><button type="button" class="tp-chip sel" data-act="oadd">추가</button></div>
    ${o.map((t, i) => `<div class="cv-item"><span class="cv-tx" style="cursor:auto">${esc(t)}</span><button type="button" class="mm-btn" data-act="odel" data-v="${i}" aria-label="삭제">✕</button></div>`).join('') || '<div class="mm-note">항목을 2개 이상 넣어 주세요.</div>'}`;
}

/* ---------- 버튼 처리 ---------- */
const ask = m => window.confirm(m);
document.addEventListener('click', e => {
  const el = e.target.closest('[data-act]'); if (!el) return;
  const a = el.dataset.act, v = el.dataset.v;
  if (a === 'cat') { pickCat = v; openTplPicker(); }
  else if (a === 'use') previewTemplate(v);
  else if (a === 'make') startTemplate(v);
  else if (a === 'fadd') { meSyncDraft(); meDraft.data.fields.push({ key: 'f' + uid(), label: '', type: 'text' }); renderEditor(); }
  else if (a === 'fdel') { meSyncDraft(); if (meDraft.data.fields.length > 1) meDraft.data.fields.splice(+v, 1); renderEditor(); }
  else if (a === 'close') closeSub();
  else if (a === 'link') { if (window.Android && Android.openUrl) Android.openUrl(v); else window.open(v, '_blank'); }
  else if (!cur()) return;
  else if (a === 'filter') { view.filter = v; renderCustomView(); }
  else if (a === 'new') { if (cur().tpl === 'board') writePost(null); else openRecForm(null); }
  else if (a === 'open') openRecForm(v);
  else if (a === 'rsave') saveRec();
  else if (a === 'rdel') { if (ask('이 기록을 삭제할까요?')) { cur().data.items = cur().data.items.filter(x => x.id !== editId); saveMenu(); closeSub(); renderCustomView(); } }
  else if (a === 'read') readPost(v);
  else if (a === 'psave') savePost();
  else if (a === 'pedit') writePost(post());
  else if (a === 'pin') { const p = post(); p.pin = !p.pin; saveMenu(); renderCustomView(); readPost(p.id); }
  else if (a === 'pdel') { if (ask('이 글을 삭제할까요?')) { cur().data.posts = cur().data.posts.filter(x => x.id !== editId); saveMenu(); closeSub(); renderCustomView(); } }
  else if (a === 'cadd') { const t = $('tp-c').value.trim(); if (t) { post().comments.push({ t, at: Date.now() }); saveMenu(); renderCustomView(); readPost(editId); } }
  else if (a === 'cdel') { if (ask('댓글을 삭제할까요?')) { post().comments.splice(+v, 1); saveMenu(); renderCustomView(); readPost(editId); } }
  else if (a === 'inc') bump(+v);
  else if (a === 'reset') { if (ask('0으로 되돌릴까요?')) bump(0); }
  else if (a === 'hadd') { const t = $('tp-new').value.trim(); if (t) { cur().data.habits.push({ id: uid(), t }); saveMenu(); renderCustomView(); } }
  else if (a === 'hdel') { if (ask('이 습관을 삭제할까요?')) { cur().data.habits = cur().data.habits.filter(h => h.id !== v); saveMenu(); renderCustomView(); } }
  else if (a === 'htog') { const done = cur().data.done, k = el.dataset.d, L = done[k] || []; done[k] = L.includes(v) ? L.filter(x => x !== v) : L.concat(v); saveMenu(); renderCustomView(); }
  else if (a === 'roll') { const o = cur().data.options; if (o.length < 2) { showToast('항목을 2개 이상 넣어 주세요'); return; } rolled = o[Math.floor(Math.random() * o.length)]; renderCustomView(); }
  else if (a === 'oadd') { const t = $('tp-new').value.trim(); if (t) { cur().data.options.push(t); saveMenu(); renderCustomView(); } }
  else if (a === 'odel') { cur().data.options.splice(+v, 1); saveMenu(); renderCustomView(); }
});
document.addEventListener('keydown', e => {   // 엔터로 바로 추가
  if (e.key !== 'Enter' || e.isComposing) return;
  const id = e.target.id;
  if (id === 'tp-c' || id === 'tp-new') { const b = e.target.parentElement.querySelector('[data-act]'); if (b) b.click(); }
});

/* 뒤로가기: 기록/글 화면을 먼저 닫는다 */
const baseBack = window.pbBack;
window.pbBack = function () {
  if (mmOpen('tp-item') && !mmOpen('menu-edit')) { closeSub(); return true; }
  return baseBack();
};

window.PB_TEMPLATES = T;
})();
