# IP 관리 장부

1인용 IP·방화벽 정책 장부입니다. IPv4 주소/대역과 방화벽 정책을 기록하고, IP를 검색하면 그 IP가 속한 대역과 관련 정책을 한 화면에서 보여줍니다. 로그인·권한·변경 이력·장비 연동은 없습니다.

## 요구 사항

- Java 21

## 실행

```
./gradlew bootRun
```

브라우저에서 http://localhost:8080 으로 접속합니다.

화면: 검색 `/`, IP 관리 `/ips`, 정책 관리 `/policies`, 엑셀 가져오기·내보내기 `/data`.

## 데이터 위치와 백업

- 데이터는 `./data/ipmg.mv.db` (H2 파일 DB)에 저장됩니다. `data/`는 git에 포함되지 않습니다.
- 백업: `/data` 화면에서 엑셀로 내보내기, 또는 앱을 종료한 상태에서 `data/ipmg.mv.db` 파일을 복사합니다.
- 복원: 내보낸 엑셀을 `/data`에서 가져오기(추가 또는 전체 교체)하거나, 앱 종료 후 DB 파일을 되돌립니다.

## 엑셀 형식

헤더 이름이 다르면 `src/main/java/com/ipmg/excel/ExcelColumns.java`만 수정하세요. 헤더는 공백·대소문자를 무시하고 비교합니다. 내보내기는 아래 정식 이름을 사용합니다.

### 시트 `IP`

| 열 | 필수 | 가져오기에서 인정하는 다른 이름 |
|---|---|---|
| 주소 | 필수 | IP, IP주소, IP 주소 |
| 사용자 | 선택 | |
| 용도 | 선택 | |
| 상태 | 필수 | |
| 비고 | 선택 | |

### 시트 `정책`

| 열 | 필수 | 가져오기에서 인정하는 다른 이름 |
|---|---|---|
| 정책명 | 선택 | |
| 출발지 | 필수 | |
| 목적지 | 필수 | |
| 프로토콜 | 필수 | |
| 포트 | 선택 | |
| 동작 | 필수 | |
| 설명 | 선택 | |

### 값 표기

| 열 | 인정하는 값 (공백 무시, 대소문자 무시) |
|---|---|
| 상태 | 사용 중(사용중) / IN_USE → 사용 중, 예약 / RESERVED → 예약, 미사용 / FREE → 미사용 |
| 동작 | 허용 / ALLOW / PERMIT → 허용, 차단 / DENY / DROP → 차단 |

알 수 없는 값은 기본값으로 채우지 않고 해당 행의 오류로 표시됩니다.

## 문서

- 설계: [docs/superpowers/specs/2026-12-02-ip-firewall-manager-design.md](docs/superpowers/specs/2026-12-02-ip-firewall-manager-design.md)
- 구현 계획: [docs/superpowers/plans/2026-12-02-ip-firewall-manager.md](docs/superpowers/plans/2026-12-02-ip-firewall-manager.md)
