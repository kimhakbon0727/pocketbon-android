# PocketBon Android (전화·문자 기본앱 포함)

## APK 만들기 (GitHub 클라우드 빌드)
1. github.com 에서 새 저장소(Repository) 생성
2. 이 폴더 안의 **모든 파일(.github 폴더 포함)** 을 저장소에 업로드 (main 브랜치)
3. 저장소 > Actions > "Build APK" > Run workflow (push 하면 자동 실행)
4. 완료 후 Artifacts 의 `PocketBon-apk` 다운로드 → 압축 해제 → app-debug.apk

## 폰에 설치
1. APK를 폰으로 옮겨 실행 → "출처를 알 수 없는 앱 설치" 허용
2. 앱 실행 → 권한 허용
3. 우측 하단 📞 버튼 → 상단 "기본앱 설정" → 전화앱·문자앱 기본값으로 지정
   (SMS/통화기록 권한은 기본앱으로 지정해야 허용되는 경우가 많음)

## 카카오맵
카카오 개발자 콘솔 > 내 애플리케이션 > 플랫폼 > Web 사이트 도메인에
`https://appassets.androidplatform.net` 추가

## 아직 없는 것
MMS(사진 문자), 통화 중 키패드/보류/3자통화, 연락처 추가·편집, 통화기록 삭제, 앱 아이콘(기본 아이콘 사용)
