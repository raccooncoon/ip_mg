# IP·방화벽 정책 관리 사이트 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** IP 기록과 방화벽 정책을 저장하고, IP로 사용 여부·사용자·용도·연결 정책을 즉시 조회하는 1인용 로컬 웹 사이트.

**Architecture:** Spring Boot MVC + Thymeleaf 서버 렌더링, H2 파일 DB. IP 판단 로직은 `IpRange` 값 객체 하나에 모으고, IP↔정책 연결은 저장하지 않고 조회 시 계산한다. 기능 단위 패키지(`common`, `ip`, `policy`, `search`, `excel`)에 엔티티·서비스·컨트롤러를 함께 둔다.

**Tech Stack:** Java 21, Spring Boot 3.5.16, Gradle 8.14 (wrapper), Spring Web MVC, Thymeleaf, Spring Data JPA, Bean Validation, H2, `com.github.seancfoley:ipaddress:5.6.2`, `org.apache.poi:poi-ooxml:5.5.1`, JUnit 5 + AssertJ + MockMvc.

**Spec:** `docs/superpowers/specs/2026-12-02-ip-firewall-manager-design.md`

## Global Constraints

- 루트 패키지 `com.ipmg`, 기능 패키지 `common`, `ip`, `policy`, `search`, `excel`.
- IPv4만 지원. IPv6 입력은 "IPv4만 지원합니다" 오류.
- H2 파일 DB 경로 `./data/ipmg` (`jdbc:h2:file:./data/ipmg`), `data/`는 `.gitignore`. 스키마는 `spring.jpa.hibernate.ddl-auto=update` (빌더 판단 항목, 이 계획에서 확정).
- 테스트는 `src/test/resources/application.properties`에서 `jdbc:h2:mem:ipmg;DB_CLOSE_DELAY=-1`, `ddl-auto=create-drop`.
- 외부 CDN 금지. CSS는 `src/main/resources/static/app.css` 한 파일.
- 모든 사용자 노출 문구는 한국어. 입력값은 앞뒤 공백 제거 후 처리.
- 잘못된 입력은 500이 아니라 화면 오류 메시지로 보여준다.
- 로그인·권한·변경 이력·장비 연동 없음.
- 실행: `./gradlew bootRun` → `http://localhost:8080`.

## Review Focus

1. **앞뒤 공백·탭이 섞인 입력** (검색창, 폼, 엑셀 셀) → trim 후 정상 처리. Task 1, Task 8 테스트.
2. **엑셀 끝의 빈 행, 숫자 서식 셀** (포트 `443`이 숫자 셀) → 빈 행은 무시, 숫자는 `443`(소수점 없이) 문자열로 읽음. Task 8 테스트.
3. **앞자리 0이 붙은 IP** (`010.000.001.025`) → `10.0.1.25`로 해석(10진수). Task 1 테스트.
4. **엑셀 상태/동작 칸의 알 수 없는 값** (`사용함`) → 기본값으로 채우지 않고 행 오류("알 수 없는 상태: 사용함"). Task 8 테스트.
5. **수정으로 다른 기록과 같은 주소가 되는 경우**, `any`/`ANY`/`0.0.0.0/0` 표기 차이로 같은 정책이 중복 등록되는 경우 → 중복 오류(500 아님). Task 2, Task 3 테스트.

---

## File Structure

```
build.gradle, settings.gradle, gradlew*, gradle/wrapper/*, .gitignore
src/main/java/com/ipmg/
  IpmgApplication.java
  common/IpRange.java              IP/CIDR 파싱·정규화·포함·겹침·부분입력 해석
  common/InvalidIpException.java
  common/DuplicateException.java   중복 주소/정책 (메시지 포함 RuntimeException)
  ip/IpStatus.java                 IN_USE("사용 중"), RESERVED("예약"), FREE("미사용")
  ip/IpRecord.java                 엔티티
  ip/IpRecordRepository.java
  ip/IpRecordForm.java             폼/가져오기 공용 입력 record
  ip/IpRecordService.java
  ip/IpRecordController.java       /ips
  policy/Protocol.java             TCP, UDP, ICMP, ANY
  policy/PolicyAction.java         ALLOW("허용"), DENY("차단")
  policy/FirewallPolicy.java       엔티티
  policy/FirewallPolicyRepository.java
  policy/FirewallPolicyForm.java
  policy/FirewallPolicyService.java
  policy/FirewallPolicyController.java  /policies
  search/SearchResult.java         sealed interface + 결과 record들
  search/SearchService.java
  search/SearchController.java     /
  excel/ExcelColumns.java          시트명·헤더 별칭·값 매핑 (형식 변경 시 이 파일만 수정)
  excel/ImportMode.java            ADD, REPLACE
  excel/RowResult.java, ImportPreview.java, ImportSummary.java
  excel/ExcelImportParser.java
  excel/ExcelImportService.java
  excel/ExcelExportService.java
  excel/ExcelController.java       /data
src/main/resources/
  application.properties
  static/app.css
  templates/layout.html, search.html, ips/list.html, ips/form.html,
            policies/list.html, policies/form.html, data/index.html, data/preview.html
src/test/java/com/ipmg/... (각 클래스별 테스트)
README.md (투두 앱 내용을 이 프로젝트 내용으로 교체)
```

기존 투두 앱 파일(`index.html`, `style.css`, `app.js`)은 Task 10에서 삭제한다.

---

### Task 1: 프로젝트 골격 + `IpRange`

**Files:**
- Create: `build.gradle`, `settings.gradle`, gradle wrapper, `.gitignore`, `IpmgApplication.java`, `application.properties`, `src/test/resources/application.properties`
- Create: `common/IpRange.java`, `common/InvalidIpException.java`, `common/DuplicateException.java`
- Test: `src/test/java/com/ipmg/common/IpRangeTest.java`

**Interfaces:**
- Produces:
  - `record IpRange(String text, int prefixLength, long start, long end)` — `text`는 정규화 표기: 단일 호스트는 `10.0.1.25`(접미사 없음), 대역은 `10.0.1.0/24`, 전체는 `0.0.0.0/0`.
  - `static IpRange parse(String input)` — trim, `any`(대소문자 무관) → `0.0.0.0/0`, 호스트 비트 제거. 실패 시 `InvalidIpException(String message)`.
  - `static boolean wasNormalized(String input, IpRange parsed)` — trim한 입력과 `text`가 다르면 true (`10.0.1.5/24`, `10.0.1.25/32`).
  - `static Optional<IpRange> parseQuery(String input)` — 검색용. `^[0-9.*/ ]+$`가 아니면 `Optional.empty()`(텍스트 검색). 부분입력 `10.0.1`/`10.0.1.*` → `/24`, `10.0`/`10.0.*` → `/16`, `10`/`10.*` → `/8`. 형식은 IP인데 값이 잘못되면 `InvalidIpException`.
  - `boolean isHost()` (prefix 32), `boolean isAny()` (prefix 0), `boolean contains(IpRange other)`, `boolean overlaps(IpRange other)`
  - `static Comparator<IpRange> NUMERIC` — start 오름차순, 같으면 prefix 오름차순.
  - `class DuplicateException extends RuntimeException` (메시지 생성자)

- [ ] **Step 1: 골격 생성**
  `gradle wrapper --gradle-version 8.14.3`. `build.gradle`: plugins `org.springframework.boot` 3.5.16, `io.spring.dependency-management` 1.1.7, java toolchain 21. 의존성: web, thymeleaf, data-jpa, validation, h2(runtimeOnly), ipaddress 5.6.2, poi-ooxml 5.5.1, test starter. `.gitignore`: `build/`, `.gradle/`, `data/`. `application.properties`: Global Constraints의 datasource/ddl-auto, `spring.servlet.multipart.max-file-size=10MB`.

- [ ] **Step 2: 실패 테스트 작성** (`IpRangeTest`)

```java
@Test void 단일IP() { var r = IpRange.parse(" 10.0.1.25 "); assertThat(r.text()).isEqualTo("10.0.1.25"); assertThat(r.isHost()).isTrue(); }
@Test void 슬래시32는_단일IP로() { assertThat(IpRange.parse("10.0.1.25/32").text()).isEqualTo("10.0.1.25"); }
@Test void 호스트비트_정규화() { var r = IpRange.parse("10.0.1.5/24"); assertThat(r.text()).isEqualTo("10.0.1.0/24"); assertThat(IpRange.wasNormalized("10.0.1.5/24", r)).isTrue(); }
@Test void any() { assertThat(IpRange.parse("ANY").text()).isEqualTo("0.0.0.0/0"); assertThat(IpRange.parse("any").isAny()).isTrue(); }
@Test void 앞자리0은_10진수() { assertThat(IpRange.parse("010.000.001.025").text()).isEqualTo("10.0.1.25"); }
@Test void 포함() { assertThat(IpRange.parse("10.0.1.0/24").contains(IpRange.parse("10.0.1.255"))).isTrue();
                   assertThat(IpRange.parse("10.0.1.0/24").contains(IpRange.parse("10.0.2.0"))).isFalse();
                   assertThat(IpRange.parse("0.0.0.0/0").contains(IpRange.parse("192.168.0.1"))).isTrue(); }
@Test void 겹침() { assertThat(IpRange.parse("10.0.0.0/16").overlaps(IpRange.parse("10.0.1.0/24"))).isTrue();
                  assertThat(IpRange.parse("10.0.1.0/24").overlaps(IpRange.parse("10.0.2.0/24"))).isFalse(); }
@Test void 잘못된입력() { assertThatThrownBy(() -> IpRange.parse("10.0.1.300")).isInstanceOf(InvalidIpException.class);
                      assertThatThrownBy(() -> IpRange.parse("10.0.1.0/33")).isInstanceOf(InvalidIpException.class);
                      assertThatThrownBy(() -> IpRange.parse("::1")).hasMessageContaining("IPv4만 지원합니다"); }
@Test void 부분입력() { assertThat(IpRange.parseQuery("10.0.1").get().text()).isEqualTo("10.0.1.0/24");
                     assertThat(IpRange.parseQuery("10.0.1.*").get().text()).isEqualTo("10.0.1.0/24");
                     assertThat(IpRange.parseQuery("10.0.*").get().text()).isEqualTo("10.0.0.0/16");
                     assertThat(IpRange.parseQuery("김철수")).isEmpty();
                     assertThatThrownBy(() -> IpRange.parseQuery("10.0.1.999")).isInstanceOf(InvalidIpException.class); }
@Test void 숫자정렬() { var l = Stream.of("10.0.1.10","10.0.1.9","10.0.1.0/24").map(IpRange::parse).sorted(IpRange.NUMERIC).map(IpRange::text).toList();
                     assertThat(l).containsExactly("10.0.1.0/24","10.0.1.9","10.0.1.10"); }
```

- [ ] **Step 3: 실패 확인** — `./gradlew test --tests '*IpRangeTest'` → 컴파일 실패(IpRange 없음)

- [ ] **Step 4: 구현** — 파싱은 `IPAddressString(input).getAddress()` 사용, `isIPv4()` 아니면 예외. 앞자리 0 처리는 `IPAddressStringParameters`에서 `allowLeadingZeros(true)` + `inet_aton` 8진수 해석 비활성화(`allow_inet_aton(false)`). `start`/`end`는 `getLower()/getUpper()`의 `longValue()`. 부분입력은 `*`를 제거하고 옥텟 수(1~3)로 `.0` 채움 + `/8·16·24`를 붙여 `parse`에 위임.

- [ ] **Step 5: 통과 확인** — `./gradlew test --tests '*IpRangeTest'` → PASS. `./gradlew bootRun`이 기동되는지 한 번 확인 후 종료.

- [ ] **Step 6: Commit** — `git commit -m "feat: add Spring Boot skeleton and IpRange value object"`

---

### Task 2: IP 기록 도메인 (`ip` 패키지 서비스 계층)

**Files:**
- Create: `ip/IpStatus.java`, `ip/IpRecord.java`, `ip/IpRecordRepository.java`, `ip/IpRecordForm.java`, `ip/IpRecordService.java`
- Test: `src/test/java/com/ipmg/ip/IpRecordServiceTest.java` (`@SpringBootTest @Transactional`)

**Interfaces:**
- Consumes: `IpRange.parse`, `IpRange.NUMERIC`, `DuplicateException`
- Produces:
  - `enum IpStatus { IN_USE("사용 중"), RESERVED("예약"), FREE("미사용"); String label() }`
  - `@Entity IpRecord` — `Long id`, `@Column(unique=true, nullable=false) String address`(정규화 text), `String owner`, `String purpose`, `@Enumerated(STRING) IpStatus status`, `String memo`, `LocalDateTime createdAt, updatedAt`(`@PrePersist/@PreUpdate`). `IpRange range()` 편의 메서드.
  - `record IpRecordForm(@NotBlank(message="주소를 입력하세요") String address, String owner, String purpose, @NotNull IpStatus status, String memo)` + `static IpRecordForm from(IpRecord)`
  - `IpRecordRepository extends JpaRepository<IpRecord, Long>` + `Optional<IpRecord> findByAddress(String)`
  - `IpRecordService`: `List<IpRecord> findAllSorted()`, `Optional<IpRecord> findById(Long)`, `IpRecord create(IpRecordForm)`, `IpRecord update(Long id, IpRecordForm)`, `void delete(Long id)`, `void deleteAll()`, `boolean existsAddress(String normalized)`
  - 중복 메시지: `"이미 등록된 주소입니다: 10.0.1.25"`

- [ ] **Step 1: 실패 테스트 작성**

```java
@Test void 등록시_정규화저장() { var r = service.create(new IpRecordForm(" 10.0.1.5/24 ", "인프라팀", "서버 대역", IpStatus.IN_USE, null)); assertThat(r.getAddress()).isEqualTo("10.0.1.0/24"); }
@Test void 중복등록_거부() { service.create(form("10.0.1.25")); assertThatThrownBy(() -> service.create(form("10.0.1.25/32"))).isInstanceOf(DuplicateException.class).hasMessage("이미 등록된 주소입니다: 10.0.1.25"); }
@Test void 수정으로_중복되면_거부() { service.create(form("10.0.1.25")); var b = service.create(form("10.0.1.26"));
                              assertThatThrownBy(() -> service.update(b.getId(), form("10.0.1.25"))).isInstanceOf(DuplicateException.class); }
@Test void 자기자신_주소유지_수정허용() { var a = service.create(form("10.0.1.25")); assertThat(service.update(a.getId(), new IpRecordForm("10.0.1.25", "새사용자", null, IpStatus.RESERVED, null)).getOwner()).isEqualTo("새사용자"); }
@Test void 숫자순정렬() { service.create(form("10.0.1.10")); service.create(form("10.0.1.9")); assertThat(service.findAllSorted()).extracting(IpRecord::getAddress).containsExactly("10.0.1.9", "10.0.1.10"); }
@Test void 잘못된주소() { assertThatThrownBy(() -> service.create(form("10.0.1.300"))).isInstanceOf(InvalidIpException.class); }
```
(`form(addr)`은 테스트 내 헬퍼: `new IpRecordForm(addr, "u", "p", IpStatus.IN_USE, null)`)

- [ ] **Step 2: 실패 확인** — `./gradlew test --tests '*IpRecordServiceTest'` → 컴파일 실패
- [ ] **Step 3: 구현** — 문자열 필드는 trim, 빈 문자열은 null로 저장.
- [ ] **Step 4: 통과 확인** — 같은 명령 → PASS
- [ ] **Step 5: Commit** — `git commit -m "feat: add IP record domain and service"`

---

### Task 3: 방화벽 정책 도메인 (`policy` 패키지 서비스 계층)

**Files:**
- Create: `policy/Protocol.java`, `policy/PolicyAction.java`, `policy/FirewallPolicy.java`, `policy/FirewallPolicyRepository.java`, `policy/FirewallPolicyForm.java`, `policy/FirewallPolicyService.java`
- Test: `src/test/java/com/ipmg/policy/FirewallPolicyServiceTest.java`

**Interfaces:**
- Consumes: `IpRange.parse`, `DuplicateException`
- Produces:
  - `enum Protocol { TCP, UDP, ICMP, ANY }`, `enum PolicyAction { ALLOW("허용"), DENY("차단"); String label() }`
  - `@Entity FirewallPolicy` — `Long id`, `String name`, `String source`, `String destination`(정규화 text), `Protocol protocol`, `String ports`, `PolicyAction action`, `String description`, timestamps. `IpRange sourceRange()`, `IpRange destinationRange()`.
  - `record FirewallPolicyForm(String name, @NotBlank String source, @NotBlank String destination, @NotNull Protocol protocol, String ports, @NotNull PolicyAction action, String description)` + `from(FirewallPolicy)`
  - `FirewallPolicyService`: `List<FirewallPolicy> findAll()`(id 순), `Optional<FirewallPolicy> findById(Long)`, `create(FirewallPolicyForm)`, `update(Long, FirewallPolicyForm)`, `delete(Long)`, `deleteAll()`, `boolean isDuplicate(FirewallPolicyForm form, Long excludeId)`
  - 중복 키: 정규화 source + destination + protocol + ports(공백 제거) + action. 메시지 `"동일한 정책이 이미 있습니다"`.
  - 포트: `static String normalizePorts(String raw)` (Task 8에서 재사용). 비어 있으면 null. 공백 제거 후 `^\d{1,5}(-\d{1,5})?(,\d{1,5}(-\d{1,5})?)*$` 아니면 `IllegalArgumentException("포트 형식이 잘못되었습니다: …")`. (검증 수준은 빌더 판단 항목, 이 계획에서 확정)

- [ ] **Step 1: 실패 테스트 작성**

```java
@Test void any표기_정규화() { var p = service.create(new FirewallPolicyForm(null, "any", "10.0.1.25", Protocol.TCP, "443", PolicyAction.ALLOW, null)); assertThat(p.getSource()).isEqualTo("0.0.0.0/0"); }
@Test void 표기만다른_중복거부() { service.create(new FirewallPolicyForm(null, "any", "10.0.1.25", Protocol.TCP, "80, 443", PolicyAction.ALLOW, null));
    assertThatThrownBy(() -> service.create(new FirewallPolicyForm("다른이름", "0.0.0.0/0", "10.0.1.25/32", Protocol.TCP, "80,443", PolicyAction.ALLOW, null))).isInstanceOf(DuplicateException.class).hasMessage("동일한 정책이 이미 있습니다"); }
@Test void 동작다르면_중복아님() { /* 위와 같은 정책에 DENY → 저장됨 */ }
@Test void 포트형식오류() { assertThatThrownBy(() -> service.create(new FirewallPolicyForm(null, "10.0.1.1", "10.0.1.2", Protocol.TCP, "80~90", PolicyAction.ALLOW, null))).hasMessageContaining("포트 형식"); }
@Test void 수정시_자기자신은_중복아님() { /* create 후 같은 값으로 update → 성공 */ }
```

- [ ] **Step 2: 실패 확인** — `./gradlew test --tests '*FirewallPolicyServiceTest'`
- [ ] **Step 3: 구현** — 중복 판단은 `findAll()` 스트림 비교(수천 건 규모, 스펙 5장 근거).
- [ ] **Step 4: 통과 확인**
- [ ] **Step 5: Commit** — `git commit -m "feat: add firewall policy domain and service"`

---

### Task 4: 검색 판단 (`SearchService`)

**Files:**
- Create: `search/SearchResult.java`, `search/SearchService.java`
- Test: `src/test/java/com/ipmg/search/SearchServiceTest.java`

**Interfaces:**
- Consumes: `IpRange.parseQuery`, `IpRange.wasNormalized`, `IpRecordService.findAllSorted()`, `FirewallPolicyService.findAll()`
- Produces:

```java
public sealed interface SearchResult {
    enum State { EXACT, IN_RANGE, UNREGISTERED }
    record Host(String query, String notice, State state, IpStatus status /* UNREGISTERED면 null */,
                Optional<IpRecord> exact, List<IpRecord> containingRanges /* 좁은 대역 먼저 */,
                List<FirewallPolicy> policies, List<FirewallPolicy> anyPolicies) implements SearchResult {}
    record Range(String query, String notice, List<IpRecord> records /* 겹치는 기록, 숫자순 */,
                 List<FirewallPolicy> policies, List<FirewallPolicy> anyPolicies) implements SearchResult {}
    record Text(String query, List<IpRecord> records, List<FirewallPolicy> policies) implements SearchResult {}
    record Invalid(String query, String message) implements SearchResult {}
    record Empty() implements SearchResult {}
}
```
  - `SearchResult search(String query)` — null/공백 → `Empty`.
  - 규칙 (스펙 7.2):
    - Host: exact = 같은 address 기록. containingRanges = exact가 아닌 대역 기록 중 query를 포함하는 것, prefix 내림차순. state/status: exact 있으면 `EXACT` + exact.status, 없고 containingRanges 있으면 `IN_RANGE` + 첫 대역 status, 둘 다 없으면 `UNREGISTERED` + null.
    - 정책 분류: `matched` = (source가 any가 아니고 query를 포함/겹침) 또는 (destination이 any가 아니고 query를 포함/겹침). `matched`면 `policies`. 아니고 source나 destination 중 하나라도 any면 `anyPolicies`. 둘 다 아니면 제외.
    - notice: 정규화됐으면 `"10.0.1.0/24(으)로 해석했습니다"`, 부분입력도 동일 문구.
    - Text: owner/purpose/memo/address, 정책 name/description에 대소문자 무시 부분일치.

- [ ] **Step 1: 실패 테스트 작성** (`@SpringBootTest @Transactional`, 각 테스트에서 서비스로 데이터 생성)

```java
@Test void 정확일치() { ip("10.0.1.25", IN_USE, "김철수"); var r = (Host) search.search("10.0.1.25");
    assertThat(r.state()).isEqualTo(EXACT); assertThat(r.status()).isEqualTo(IN_USE); assertThat(r.exact()).map(IpRecord::getOwner).contains("김철수"); }
@Test void 대역포함_좁은대역먼저() { ip("10.0.0.0/16", RESERVED); ip("10.0.1.0/24", IN_USE); var r = (Host) search.search("10.0.1.77");
    assertThat(r.state()).isEqualTo(IN_RANGE); assertThat(r.status()).isEqualTo(IN_USE);
    assertThat(r.containingRanges()).extracting(IpRecord::getAddress).containsExactly("10.0.1.0/24", "10.0.0.0/16"); }
@Test void 정확일치_FREE는_FREE() { ip("10.0.1.25", FREE); assertThat(((Host) search.search("10.0.1.25")).status()).isEqualTo(FREE); }
@Test void 미등록() { var r = (Host) search.search("192.168.0.1"); assertThat(r.state()).isEqualTo(UNREGISTERED); assertThat(r.status()).isNull(); }
@Test void 연결정책과_any정책_분리() { policy("10.0.1.0/24", "10.0.3.0/24"); policy("any", "10.0.1.25"); policy("10.9.9.9", "10.8.8.8");
    var r = (Host) search.search("10.0.1.25");
    assertThat(r.policies()).extracting(FirewallPolicy::getSource).containsExactlyInAnyOrder("10.0.1.0/24", "0.0.0.0/0");
    // any→10.0.1.25 는 목적지(10.0.1.25)가 any가 아닌 쪽에서 매칭되므로 policies
    policy("any", "any"); assertThat(((Host) search.search("10.0.1.25")).anyPolicies()).hasSize(1); }
@Test void 부분입력은_대역검색() { ip("10.0.1.25", IN_USE); ip("10.0.2.1", IN_USE); var r = (Range) search.search("10.0.1.*");
    assertThat(r.notice()).isEqualTo("10.0.1.0/24(으)로 해석했습니다"); assertThat(r.records()).extracting(IpRecord::getAddress).containsExactly("10.0.1.25"); }
@Test void 텍스트검색() { ip("10.0.1.25", IN_USE, "김철수"); assertThat(((Text) search.search(" 김철 ")).records()).hasSize(1); }
@Test void 잘못된IP() { assertThat(search.search("10.0.1.300")).isInstanceOf(Invalid.class); }
@Test void 빈검색() { assertThat(search.search("  ")).isInstanceOf(Empty.class); }
```

- [ ] **Step 2: 실패 확인** — `./gradlew test --tests '*SearchServiceTest'`
- [ ] **Step 3: 구현** — 스트림 필터링만 사용 (DB 범위 쿼리 없음, 스펙 5장).
- [ ] **Step 4: 통과 확인**
- [ ] **Step 5: Commit** — `git commit -m "feat: add search service with range and policy matching"`

---

### Task 5: 공통 레이아웃 + 검색 화면 (`/`)

**Files:**
- Create: `templates/layout.html`, `templates/search.html`, `static/app.css`, `search/SearchController.java`
- Test: `src/test/java/com/ipmg/search/SearchControllerTest.java` (`@SpringBootTest @AutoConfigureMockMvc @Transactional`)

**Interfaces:**
- Consumes: `SearchService.search(String)`, `IpStatus.label()`, `PolicyAction.label()`
- Produces: `layout.html`의 fragment `layout(title, content)` — 상단 내비게이션: `검색(/)`, `IP 목록(/ips)`, `방화벽 정책(/policies)`, `가져오기/내보내기(/data)`. Task 6, 7, 9가 이 fragment를 사용. 플래시 메시지 모델 키 `message`(성공), `error`(오류)를 layout에서 표시.

- [ ] **Step 1: 실패 테스트 작성**

```java
@Test void 첫화면에_검색창() throws Exception { mvc.perform(get("/")).andExpect(status().isOk()).andExpect(content().string(containsString("name=\"q\""))); }
@Test void 사용중_표시() { /* 10.0.1.25 IN_USE 김철수 생성 후 GET /?q=10.0.1.25 → "사용 중", "김철수" 포함 */ }
@Test void 미등록_등록버튼() { /* GET /?q=192.168.0.1 → "기록 없음" 및 href="/ips/new?address=192.168.0.1" 포함 */ }
@Test void 잘못된입력_오류메시지_200() { /* GET /?q=10.0.1.300 → status 200, InvalidIpException 메시지 포함 */ }
```

- [ ] **Step 2: 실패 확인** — `./gradlew test --tests '*SearchControllerTest'`
- [ ] **Step 3: 구현** — `GET /?q=` 하나. 검색창은 `autofocus`. 결과 타입별 Thymeleaf 분기(`th:if="${result instanceof T(com.ipmg.search.SearchResult.Host)}"` 등). 화면 문구: 상태 배지(`사용 중`/`예약`/`미사용`), IN_RANGE면 `대역에 포함 — 사용 중`, UNREGISTERED면 `미사용 — 기록 없음` + `이 IP로 등록` 버튼. 연결 정책 표 열: 출발지, 목적지, 프로토콜/포트, 동작, 설명. any 정책은 `<details><summary>전체 대상(any) 정책 N건</summary>`. 레이아웃은 스펙 6.1 스케치를 따름.
- [ ] **Step 4: 통과 확인**
- [ ] **Step 5: Commit** — `git commit -m "feat: add layout and search page"`

---

### Task 6: IP 목록·등록·수정·삭제 화면 (`/ips`)

**Files:**
- Create: `ip/IpRecordController.java`, `templates/ips/list.html`, `templates/ips/form.html`
- Test: `src/test/java/com/ipmg/ip/IpRecordControllerTest.java`

**Interfaces:**
- Consumes: `IpRecordService`, `IpRecordForm`, `IpRange.wasNormalized`, layout fragment
- Produces: 라우트 `GET /ips?status=&q=`, `GET /ips/new?address=`, `POST /ips`, `GET /ips/{id}/edit`, `POST /ips/{id}`, `POST /ips/{id}/delete`

- [ ] **Step 1: 실패 테스트 작성**

```java
@Test void 등록후_목록으로_리다이렉트() { /* POST /ips address=10.0.1.25 status=IN_USE → 3xx /ips, 이후 GET /ips 에 10.0.1.25 */ }
@Test void 정규화안내() { /* POST /ips address=10.0.1.5/24 → flash message "10.0.1.0/24(으)로 저장했습니다" */ }
@Test void 중복은_폼에_오류() { /* 같은 주소 두 번 POST → 200, 폼 다시 표시, "이미 등록된 주소입니다" */ }
@Test void 주소누락_검증오류() { /* address="" → 200, "주소를 입력하세요" */ }
@Test void 새로등록_주소미리채움() { /* GET /ips/new?address=192.168.0.1 → value="192.168.0.1" */ }
@Test void 상태필터() { /* IN_USE 1건, FREE 1건 → GET /ips?status=FREE 에 FREE 건만 */ }
@Test void 삭제() { /* POST /ips/{id}/delete → 목록에서 사라짐 */ }
```

- [ ] **Step 2: 실패 확인** — `./gradlew test --tests '*IpRecordControllerTest'`
- [ ] **Step 3: 구현** — `DuplicateException`, `InvalidIpException`은 컨트롤러에서 잡아 `BindingResult.rejectValue("address", …)`. 삭제 버튼은 `onsubmit="return confirm('삭제할까요?')"`. 목록 열: 주소, 상태, 사용자, 용도, 수정일(`yyyy-MM-dd`). 텍스트 필터는 주소·사용자·용도·비고 부분일치.
- [ ] **Step 4: 통과 확인**
- [ ] **Step 5: Commit** — `git commit -m "feat: add IP record list and form pages"`

---

### Task 7: 방화벽 정책 목록·등록·수정·삭제 화면 (`/policies`)

**Files:**
- Create: `policy/FirewallPolicyController.java`, `templates/policies/list.html`, `templates/policies/form.html`
- Test: `src/test/java/com/ipmg/policy/FirewallPolicyControllerTest.java`

**Interfaces:**
- Consumes: `FirewallPolicyService`, `FirewallPolicyForm`, layout fragment
- Produces: `GET /policies?q=`, `GET /policies/new`, `POST /policies`, `GET /policies/{id}/edit`, `POST /policies/{id}`, `POST /policies/{id}/delete`

- [ ] **Step 1: 실패 테스트 작성** — Task 6과 같은 형태: 등록→목록 표시(`0.0.0.0/0`은 목록에서 `any`로 표시), 중복 → 폼 오류 "동일한 정책이 이미 있습니다", 포트 형식 오류 → 폼 오류, 잘못된 출발지 → 폼 오류, 삭제.
- [ ] **Step 2: 실패 확인** — `./gradlew test --tests '*FirewallPolicyControllerTest'`
- [ ] **Step 3: 구현** — 목록 열: 이름, 출발지, 목적지, 프로토콜/포트, 동작, 설명. 프로토콜·동작은 `<select>`.
- [ ] **Step 4: 통과 확인**
- [ ] **Step 5: Commit** — `git commit -m "feat: add firewall policy list and form pages"`

---

### Task 8: 엑셀 파싱·가져오기·내보내기 서비스

**Files:**
- Create: `excel/ExcelColumns.java`, `excel/ImportMode.java`, `excel/RowResult.java`, `excel/ImportPreview.java`, `excel/ImportSummary.java`, `excel/ExcelImportParser.java`, `excel/ExcelImportService.java`, `excel/ExcelExportService.java`
- Test: `src/test/java/com/ipmg/excel/ExcelImportParserTest.java`, `ExcelImportServiceTest.java`, `ExcelRoundTripTest.java` (테스트에서 POI로 워크북을 메모리 생성)

**Interfaces:**
- Consumes: `IpRecordForm`, `FirewallPolicyForm`, `IpRecordService`, `FirewallPolicyService`, `IpRange.parse`
- Produces:
  - `ExcelColumns` — 상수만 둔다. 시트명 `IP_SHEET = "IP"`, `POLICY_SHEET = "정책"`. 헤더(첫 값이 내보내기 표기, 나머지는 별칭, 비교는 공백 제거·대소문자 무시):
    - IP: 주소[`IP`,`IP주소`,`IP 주소`] (필수), 사용자, 용도, 상태 (필수), 비고
    - 정책: 정책명, 출발지 (필수), 목적지 (필수), 프로토콜 (필수), 포트, 동작 (필수), 설명
    - 값 매핑: 상태 `사용 중|사용중|IN_USE`→IN_USE, `예약|RESERVED`→RESERVED, `미사용|FREE`→FREE. 동작 `허용|ALLOW|PERMIT`→ALLOW, `차단|DENY|DROP`→DENY. 프로토콜 enum 이름 대소문자 무시.
  - `enum ImportMode { ADD, REPLACE }`
  - `record RowResult<T>(String sheet, int rowNumber /* 엑셀 행 번호, 1부터 */, T form, String error) { boolean ok() }`
  - `record ImportPreview(ImportMode mode, List<RowResult<IpRecordForm>> ipRows, List<RowResult<FirewallPolicyForm>> policyRows, List<String> sheetErrors) { long okCount(); long errorCount(); }`
  - `record ImportSummary(int ipsSaved, int policiesSaved)`
  - `ExcelImportParser.parse(InputStream) -> ImportPreview`(mode 없이 파싱만; `ImportPreview`의 mode는 null) — 시트 없음 / 필수 헤더 없음 → `sheetErrors`에 `"'정책' 시트가 없습니다"`, `"'IP' 시트에 필수 열이 없습니다: 상태"`. 모든 셀이 빈 행은 건너뜀. 셀은 `DataFormatter`로 문자열화 후 trim. 행 단위 검증: IP 주소 파싱, 정책 출발지/목적지 파싱, enum 값 매핑 실패 → `"알 수 없는 상태: 사용함"`.
  - `ExcelImportService.preview(InputStream, ImportMode) -> ImportPreview` — 파서 결과에 중복 표시를 더함: 파일 내 중복(나중 행에 `"파일 안에서 중복: 3행"`), ADD 모드면 DB 중복(`"이미 등록된 주소입니다: …"`, `"동일한 정책이 이미 있습니다"`). REPLACE 모드는 DB 중복 검사 안 함.
  - `ExcelImportService.apply(ImportPreview) -> ImportSummary` — `@Transactional`. REPLACE면 정책·IP 전체 삭제 후 ok 행 저장. 저장 중 예외 → 전체 롤백.
  - `ExcelExportService.export(OutputStream)` — `IP`, `정책` 시트, 헤더는 각 첫 표기, 상태·동작은 한글 라벨, 정책의 `0.0.0.0/0`은 `any`.

- [ ] **Step 1: 실패 테스트 작성**

```java
// ExcelImportParserTest
@Test void 헤더별칭과_열순서무관() { /* IP 시트 헤더 [상태, IP 주소, 사용자] → 행 [사용중, " 10.0.1.25 ", 김철수] → form.address "10.0.1.25", status IN_USE */ }
@Test void 빈행무시_숫자포트() { /* 정책 행 포트 셀이 숫자 443 → form.ports "443"; 마지막 빈 행 3개 → policyRows 크기 1 */ }
@Test void 알수없는상태_행오류() { /* 상태 "사용함" → ok()=false, error "알 수 없는 상태: 사용함", rowNumber 2 */ }
@Test void 잘못된주소_행오류() { /* "10.0.1.300" → 오류, 다른 정상 행은 ok */ }
@Test void 시트없음() { /* 정책 시트 없는 파일 → sheetErrors 에 "'정책' 시트가 없습니다" */ }
// ExcelImportServiceTest
@Test void ADD_DB중복은_오류표시() { /* DB에 10.0.1.25 존재, 파일에 10.0.1.25 → 해당 행 error "이미 등록된 주소입니다: 10.0.1.25" */ }
@Test void 파일내중복() { /* 2행, 3행 모두 10.0.1.25 → 3행 error "파일 안에서 중복: 2행" */ }
@Test void REPLACE_기존삭제후저장() { /* DB에 10.9.9.9, 파일에 10.0.1.25 → apply 후 findAllSorted = [10.0.1.25] */ }
@Test void apply는_ok행만저장() { /* ok 2, error 1 → ImportSummary(2, …) */ }
// ExcelRoundTripTest
@Test void 내보내고_REPLACE로_가져오면_동일() { /* IP 2건(대역 1, 단일 1), 정책 2건(any 포함) → export → deleteAll → preview(REPLACE) → apply → 주소·사용자·상태·정책 값 동일 */ }
```

- [ ] **Step 2: 실패 확인** — `./gradlew test --tests 'com.ipmg.excel.*'`
- [ ] **Step 3: 구현** — 헤더 행에서 `열 이름 → 열 인덱스` 맵을 만들고, 각 행을 `Map<String,String>`로 읽은 뒤 폼으로 변환하는 함수형 파이프라인. 행 검증은 `IpRange.parse`와 `FirewallPolicyService.normalizePorts`를 재사용.
- [ ] **Step 4: 통과 확인**
- [ ] **Step 5: Commit** — `git commit -m "feat: add Excel import/export services"`

---

### Task 9: 가져오기·내보내기 화면 (`/data`)

**Files:**
- Create: `excel/ExcelController.java`, `templates/data/index.html`, `templates/data/preview.html`
- Test: `src/test/java/com/ipmg/excel/ExcelControllerTest.java`

**Interfaces:**
- Consumes: `ExcelImportService.preview/apply`, `ExcelExportService.export`, layout fragment
- Produces: `GET /data`, `POST /data/import`(multipart `file`, `mode`), `POST /data/import/confirm`, `POST /data/import/cancel`, `GET /data/export` (파일명 `ipmg-yyyyMMdd-HHmm.xlsx`)

- [ ] **Step 1: 실패 테스트 작성**

```java
@Test void 업로드시_미리보기만_저장안함() { /* POST /data/import (정상 1행) → 200, "저장 1건 / 오류 0건" 포함, IpRecordService.findAllSorted() 비어 있음 */ }
@Test void 확인시_저장() { /* 위 세션으로 POST /data/import/confirm → 3xx /data, flash "IP 1건, 정책 0건을 저장했습니다", DB 1건 */ }
@Test void REPLACE_확인문구() { /* mode=REPLACE 미리보기에 "기존 데이터를 모두 지우고" 문구 */ }
@Test void 세션없이_확인() { /* POST /data/import/confirm (세션 미리보기 없음) → 3xx /data, flash error "미리보기가 만료되었습니다. 다시 업로드하세요" */ }
@Test void 내보내기() { /* GET /data/export → content-type spreadsheetml, Content-Disposition 에 "ipmg-" */ }
@Test void 엑셀아닌파일() { /* text/plain 업로드 → 200, "엑셀(.xlsx) 파일을 읽을 수 없습니다" */ }
```

- [ ] **Step 2: 실패 확인** — `./gradlew test --tests '*ExcelControllerTest'`
- [ ] **Step 3: 구현** — 미리보기는 `HttpSession` 속성 `importPreview`에 저장, 확인/취소 시 제거. 미리보기 화면: 요약(저장 N건 / 오류 M건), 시트 오류 목록, 오류 행 표(시트, 행, 사유)를 위에, 정상 행 표는 `<details>` 안에. 오류가 있어도 정상 행만 저장 가능.
- [ ] **Step 4: 통과 확인**
- [ ] **Step 5: Commit** — `git commit -m "feat: add Excel import/export pages"`

---

### Task 10: 마무리 — 투두 앱 제거, README, 실행 확인

**Files:**
- Delete: `index.html`, `style.css`, `app.js`
- Modify: `README.md`

- [ ] **Step 1:** 투두 앱 파일 삭제, README를 이 프로젝트 기준으로 재작성 (요구 사항 Java 21, 실행 `./gradlew bootRun`, 접속 주소, 데이터 위치 `./data/ipmg.mv.db`, 백업 방법 = 내보내기 또는 DB 파일 복사, 엑셀 형식 표 = `ExcelColumns` 내용, 헤더가 다르면 `ExcelColumns.java`만 수정).
- [ ] **Step 2:** `./gradlew build` → BUILD SUCCESSFUL, 전체 테스트 통과.
- [ ] **Step 3:** `./gradlew bootRun` 후 Playwright로 시나리오 확인: IP 대역 1건·단일 IP 1건·정책 2건 등록 → `/`에서 단일 IP, 대역 내 IP, 미등록 IP, `10.0.1.*` 검색 결과가 스펙 6.1대로 표시 → 내보내기 파일 다운로드 → 폭 400px에서 가로 스크롤 없음.
- [ ] **Step 4: Commit** — `git commit -m "chore: replace todo app with IP manager README"`
