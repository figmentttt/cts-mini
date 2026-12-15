# CTS Mini 0.2
개인 테스트용 서클 투 서치 전용 실행기. MiCTS v2.6 (parallelcc, GPL-3.0)의 실행 경로를 Java로 옮긴 독립 패키지.
원본: https://github.com/parallelcc/MiCTS/tree/v2.6
원본 실행 코드: https://github.com/parallelcc/MiCTS/blob/v2.6/app/src/main/java/com/parallelc/micts/ui/activity/MainActivity.kt

- Android 14 이상, applicationId: local.ctsmini.
- 설정, 진동, Xposed 모듈, 기기 위장 모듈, 타일, 백그라운드 서비스 없음.
- HiddenApiBypass 6.1 직접 의존성 유지: https://github.com/LSPosed/AndroidHiddenApiBypass
- 숨겨진 API 사용으로 OS/Google 앱 업데이트 시 작동하지 않을 수 있음.
- Google 앱 자체의 화면 및 검색 데이터 처리를 변경하지 않음.

## 빌드 및 설치
Actions > Android APK > 성공한 실행 > Artifacts > CTS-Mini-0.2-test에서 ZIP 다운로드.
APK 및 verification.txt 포함. APK는 개인 테스트용 임시 debug 키로 서명하되 debuggable=false.
빌드마다 서명 키가 달라질 수 있으므로 재설치가 필요할 수 있음.
기존 MiCTS 유지 후 원핸드 오퍼레이션 > 애플리케이션 실행 > CTS Mini 지정.
실제 기기 동작은 미검증. 권한, 컴포넌트, 서명 검사는 전체 보안 감사를 대체하지 않음.

## 라이선스
GPL-3.0. LICENSE 참조. 수정한 파일은 소스에 명시.
