# CLAUDE.md

NFC 태그로 취침을 기록하고, 침대 밖 태그를 찍어야만 꺼지는 강제 기상 알람 + 수면 통계 안드로이드 앱. 알람 시각에 집 안 비콘이 안 잡히면 버튼으로 끄는 기본 알람으로 울린다. 2명이 2일 안에 **시연 가능한 앱**을 만든다.
요구사항과 완료 기준은 `PRD.md`(v2.1)에 있다. 기능을 만들기 전에 해당 항목(F1~F11)을 먼저 읽는다.

> v2에서 비콘과 취침 감시를 없앴다. `BedtimeService`, `ZoneTracker`, `ZoneState`, `BEDTIME_WATCH`는 다시 만들지 않는다.
> v2.1에서 비콘을 **알람 시각의 집 확인 용도로만** 다시 쓴다(PRD F11). 상시 스캔이나 취침 감시로 넓히지 않는다.

## 일하는 방식

- 한국어로 답하고, UI 문구도 한국어로 쓴다. 코드 식별자는 영어로 쓴다.
- 한 번에 기능 하나만 구현한다. 여러 파일을 고칠 때는 먼저 짧은 계획을 보여 준다.
- PRD의 "제외 범위"에 있는 기능은 요청받기 전에는 만들지 않는다.
  - 나중에 할 일(PRD 9절 순서): 계정(F10), 디자인 개선. (앱 노래 알람음은 "번쩍 사운드"로 추가했다. `alarm/BbeonSounds.kt`, `res/raw/bbeon_*`)
  - 알람 화면에 사진·영상은 넣지 않는다. 화면에는 찍어야 할 태그를 보여 준다.
  - 지금 코드에 나중 기능용 필드나 빈 화면을 미리 만들지 않는다.
- 가장 단순한 구현을 고른다. Hilt, 멀티 모듈, UseCase 계층, 새 라이브러리는 도입하지 않는다. 꼭 필요하면 먼저 묻는다.
  - 화면 이동은 라이브러리 없이 Compose 상태와 `BackHandler`로 한다.
  - 그래프는 Compose `Canvas`로 그린다. 휠 선택기는 `LazyColumn` + 스냅으로 만든다.
- 같은 오류를 두 번 고쳐도 해결되지 않으면 멈추고, 원인 후보와 PRD의 대안을 제시한다.
- 요청과 관계없는 리팩터링이나 파일 이동은 하지 않는다.

## 기술 스택

- Kotlin, Jetpack Compose, Material 3, 단일 모듈(`app`)
- minSdk 31. targetSdk, compileSdk, AGP, Kotlin 버전은 프로젝트에 설정된 값을 유지한다.
- Room(KSP), Coroutines/Flow, Android 기본 NFC·AlarmManager·BLE(`BluetoothLeScanner`) API
- 의존성 버전은 `gradle/libs.versions.toml`에서만 관리한다.
- 패키지: `com.scsa.sleepalarm`

## 명령어

```bash
./gradlew assembleDebug        # 빌드
./gradlew testDebugUnitTest    # 단위 테스트
./gradlew installDebug         # 연결된 폰에 설치
adb logcat -s SleepAlarm       # 앱 로그 (로그 태그는 모두 "SleepAlarm")
```

Windows에서는 `gradlew.bat`을 쓴다. 기기가 여러 대면 `ANDROID_SERIAL`로 실물 폰을 지정한다.

## 폴더와 담당

브랜치 이름으로 담당을 판단한다. `feature/a-*`는 A, `feature/b-*`는 B, `docs/*`와 `chore/*`는 공동이다. 다른 브랜치라면 누구 작업인지 묻는다.

| 폴더 | 담당 | 내용 |
|---|---|---|
| `data/` | A | Room DB, DAO, 저장소 구현 (태그·알람·기록 모두) |
| `nfc/` | A | 태그 형식 파싱·생성, 태그 쓰기, 태그 인텐트 처리(수면 시작·종료) |
| `settings/` | A | 설정 탭, NFC 태그 목록·등록 화면, 계정(게스트 표시) |
| `sleep/` | A | 수면 탭, 통계 계산, 그래프, 기록 추가·수정, 목표 취침 알림 |
| `alarm/` | B | 알람 목록·상세(휠, 요일, 알람음, 태그 선택), 다음 시각 계산, `AlarmScheduler`, `AlarmReceiver`, `BootReceiver`, `AlarmService`, `AlarmActivity` |
| `beacon/` | B | iBeacon 파싱, 알람 시각 1회 스캔과 집 판정(`HomeBeacon`), 비콘 연결 화면(`BeaconSettingsScreen`) |
| `core/` | 공동 | 상태, 모델, 인터페이스, 설정 상수 |
| `ui/` | 공동 | 테마, 권한 화면, 하단 탭 골격 |

- 상대 담당 폴더는 수정하지 않는다. 필요한 변경은 사용자에게 알려 준다.
- 공동 파일(`core/`, `ui/`, `AndroidManifest.xml`, `MainActivity.kt`, `SleepAlarmApp.kt`, `libs.versions.toml`, `build.gradle.kts`)은 고치기 전에 이유를 말하고 확인을 받는다. 초기 세팅(S1, S2)은 B가 작성했다(완료).
- `BootReceiver`(B)는 재부팅 후 알람 재예약과 함께 A의 `sleep/BedtimeReminder.kt`에 있는 `rescheduleBedtimeReminder(context)`를 호출한다. A7 전에는 TODO로 둔다.
- 설정 탭(A)에는 **비콘 연결** 항목만 두고, 누르면 B의 `beacon/BeaconSettingsScreen(onBack)`을 연다. B9 전에는 "준비 중"을 보여 준다.

## 현재 상태 (S2 완료)

- 하단 탭 3개(`ui/MainScreen.kt`)와 탭별 빈 화면(`alarm/AlarmTabScreen.kt`, `sleep/SleepTabScreen.kt`, `settings/SettingsTabScreen.kt`)이 있다. 각 담당이 자기 탭 파일을 채운다.
- 저장소는 아직 `core/Fakes.kt`의 메모리 구현이다. 태그 Fake에는 예시 태그 3개가 들어 있다. M1에서 Room 구현으로 바꾼다.
- `nfc/`와 `alarm/`에는 v1 코드(태그 내용 `bed`/`wake`, 1회 예약)가 남아 있다. 어느 단계에서 무엇을 바꿀지는 `PRD.md` 10절 "S2 완료 시점 코드 상태" 표를 따른다.
- 코드에 `TODO(A3)`, `TODO(B3)`처럼 단계 번호가 붙은 주석이 그 단계에서 고칠 곳이다.
- `beacon/`은 S1에서 지웠다. B8에서 v1의 `IBeaconParser.kt`와 테스트를 커밋 `fa29bc2`에서 복원하고, 비콘 상수·권한을 다시 넣는다.

## 공통 코드 (`core/`)

S2에서 B가 아래 이름과 시그니처로 만들었다(`core/Contracts.kt`, `core/States.kt`, `core/AppConfig.kt`). 바꿀 때는 두 사람이 합의한다.

```kotlin
enum class SleepState { IDLE, SLEEPING, RINGING }
enum class TagType { BED, WAKE }

data class NfcTag(val id: String, val type: TagType, val alias: String, val createdAt: Instant)

data class Alarm(
    val id: Long,                  // 새 알람은 0
    val hour: Int,                 // 0~23, 기기 시간대 기준
    val minute: Int,
    val days: Set<DayOfWeek>,      // 비어 있으면 1회 알람
    val label: String,
    val enabled: Boolean,
    val soundUri: String?,         // null이면 기본 알람음
    val tagIds: Set<String>,       // 해제할 기상 태그. 비어 있으면 끄기 버튼으로 끄는 기본 알람
)

data class SleepRecord(
    val id: Long,
    val startedAt: Instant?,       // 침대 태그. 없으면 null
    val wokeAt: Instant?,          // 진행 중이면 null
    val alarmId: Long?,
    val manual: Boolean,
)

interface SleepStateStore {            // SharedPreferences, 앱이 종료돼도 유지
    val state: StateFlow<SleepState>
    fun set(state: SleepState)
}

interface TagRepository {              // A 구현
    fun tags(): Flow<List<NfcTag>>
    suspend fun find(id: String): NfcTag?
    suspend fun register(tag: NfcTag)  // BED면 기존 침대 태그를 대체
    suspend fun rename(id: String, alias: String)
    suspend fun delete(id: String)     // 알람에서 뺀다. 태그가 안 남은 알람은 기본 알람으로 남는다
}

interface AlarmRepository {            // A 구현, B가 호출
    fun alarms(): Flow<List<Alarm>>    // 하루 중 시각 순
    suspend fun get(id: Long): Alarm?
    suspend fun save(alarm: Alarm): Long
    suspend fun setEnabled(id: Long, enabled: Boolean)
    suspend fun delete(id: Long)
}

interface SleepRepository {            // A 구현, B가 호출
    suspend fun startSleep(at: Instant)                    // 진행 중이면 취침 시각만 바꾼다(침대 태그를 마지막으로 찍은 시각)
    suspend fun cancelSleep()                              // 진행 중 기록 삭제
    suspend fun finish(wokeAt: Instant, alarmId: Long?)    // 진행 중 기록 완료, 없으면 startedAt 없이 생성. 같은 날 이미 일어난 기록이 있으면 무시
    suspend fun saveManual(record: SleepRecord): Long
    suspend fun delete(id: Long)
    fun history(): Flow<List<SleepRecord>>                 // 최신순
}

interface AlarmScheduler {             // B 구현
    suspend fun rescheduleAll()        // 켜진 알람의 다음 시각을 모두 다시 예약
}

// B8에서 추가
enum class HomeCheck { HOME, AWAY, UNKNOWN }  // UNKNOWN: 블루투스·위치 꺼짐, 권한 없음, 스캔 오류. HOME만 태그 필수, 나머지는 기본 알람
enum class BeaconProblem { NOT_SUPPORTED, NOT_REGISTERED, NO_PERMISSION, NO_BACKGROUND_LOCATION, BLUETOOTH_OFF, LOCATION_OFF }

// 설정 → 비콘 연결에서 등록. MAC 필수, UUID·Major·Minor 선택(Major·Minor는 UUID가 있을 때만)
data class BeaconConfig(val mac: String, val uuid: String? = null, val major: Int? = null, val minor: Int? = null)

interface HomeBeacon {                 // B 구현. 집 확인은 항상 켜져 있다(끄는 설정 없음)
    val beacon: StateFlow<BeaconConfig?>  // 등록한 비콘, 없으면 null (SharedPreferences)
    fun register(config: BeaconConfig)
    fun unregister()
    fun problem(): BeaconProblem?      // 지금 스캔할 수 없는 이유. 없으면 null (경고·알림 문구용)
    suspend fun check(): HomeCheck     // 최대 BEACON_SCAN_TIMEOUT_MS 스캔, 잡히면 즉시 HOME
}

object AppConfig {
    const val LOG_TAG = "SleepAlarm"
    const val NFC_MIME = "application/vnd.sleepalarm.tag"
    const val TAG_BED = "bed"          // 태그 내용 "bed:<UUID>"
    const val TAG_WAKE = "wake"        // 태그 내용 "wake:<UUID>"
    const val BEDTIME_EARLIEST_HOUR = 18  // 평균 취침 시각 계산: 이보다 이른 시각은 다음 날로 본다

    // 비콘 값은 고정하지 않고 사용자가 등록한다
    const val BEACON_SCAN_TIMEOUT_MS = 30_000L  // 한 번 찾는 최대 시간
    const val BEACON_PRESCAN_MS = 60_000L       // 알람 1분 전부터 찾기 시작
}
```

- 객체는 `Application` 클래스에서 만들어 공유한다. 구현이 없는 동안에는 `Fake...` 구현을 쓴다.
- 조정할 수 있는 숫자는 코드 곳곳에 쓰지 말고 `AppConfig`에 둔다.
- 기록 시각은 `Instant`로 다루고 DB에는 epoch millis로 저장한다. 화면에서만 기기 시간대로 바꾼다.
- 알람 시각은 하루 중 시각(`hour`, `minute`)으로 저장하고, 예약할 때 기기 시간대로 다음 `Instant`를 계산한다.

## 반드시 지킬 기술 규칙

### 알람 (B)
- 예약은 `AlarmManager.setAlarmClock()`을 쓴다. `WorkManager`나 `Handler`로 대신하지 않는다.
- 반복 알람은 울릴 때마다 다음 시각으로 다시 예약한다. 1회 알람은 울린 뒤 끈다.
- 재부팅 후 `BOOT_COMPLETED`에서 다시 예약한다. 매니페스트 리시버는 이것만 둔다.
- 흐름은 `AlarmReceiver` → `AlarmService` → 전체 화면 알림 → `AlarmActivity`다.
- 소리는 `AlarmService`에서 `USAGE_ALARM`으로 반복 재생한다. 화면을 닫거나 알림을 지워도 소리는 계속 나야 한다.
- **비상 해제와 다시 알림은 없다.** 지정된 기상 태그로만 끈다.
  - 예외: 비콘이 안 잡혀(`AWAY`, `UNKNOWN`) 기본 알람으로 울리면 알람 화면에 "알람 끄기" 버튼을 보여 준다. 해제 방식은 `AndroidAlarmScheduler.basicReason`에 저장한다.
  - 예외: 태그 없이 저장한 알람(`tagIds`가 비어 있음)은 비콘을 보지 않고 항상 기본 알람으로 울린다. 같은 시각에 태그 있는 알람과 같이 울려도 기본 알람이다.
  - 개발용 예외: 디버그 빌드에서만 보이는 `AlarmActivity`의 "테스트용 끄기"와 알람 탭의 "5초 뒤 알람 (테스트)" 카드. M3 전에 제거한다. 새로 만들지 않는다.
- **끄기 전에는 알람 화면에서 벗어날 수 없다.** 뒤로 가기는 막고, 상태가 `RINGING`일 때 앱·알림을 열면 `AlarmActivity`로 보낸다. 홈으로 나가면 전체 화면 알림으로 다시 띄운다. 화면 고정(Lock Task)은 쓰지 않는다.
- 알람 화면에는 찍어야 할 태그 별칭을 가장 크게 보여 준다. 사진·영상은 넣지 않는다.
- NFC, DB, 비콘에 오류가 있어도 알람은 울려야 한다. DB 저장에 실패해도 알람 해제는 완료한다.

### 비콘 집 확인 (B)
- 알람 `BEACON_PRESCAN_MS`(1분) 전에 `setExactAndAllowWhileIdle`로 미리 찾기를 예약하고, `AlarmService`가 알람 시각까지 찾다가 정각에 그 결과로 울린다. 미리 찾기가 없으면(테스트 알람, 1분 안에 맞춘 알람) 알람 시각에 최대 `BEACON_SCAN_TIMEOUT_MS` 찾는다. 상시 스캔·별도 감시 서비스는 만들지 않는다.
- 어느 경우든 울린다. `HOME`이면 기상 태그로만 끄고, `AWAY`와 `UNKNOWN`(블루투스·위치 꺼짐, 권한 없음, 스캔 오류)은 이유와 "알람 끄기" 버튼이 있는 기본 알람으로 울린다. 블루투스·위치·권한 문제는 알람 목록과 비콘 연결 화면에 미리 경고한다. 집 확인을 끄는 설정은 만들지 않는다.
- 대상 비콘은 등록한 MAC이 맞아야 하고, UUID·Major·Minor를 등록했으면 그 값도 맞아야 한다. 등록된 비콘이 없으면 `NOT_REGISTERED`(기본 알람). 화면이 꺼져도 결과가 오도록 `ScanFilter`를 건다.
- `BLUETOOTH_SCAN`에 `neverForLocation`을 붙이지 않는다(iBeacon이 걸러짐). 위치 권한과 `ACCESS_BACKGROUND_LOCATION`(위치 '항상 허용')이 필요하다. 백그라운드에서 시작된 FGS는 location 타입을 쓸 수 없어 `FOREGROUND_SERVICE_LOCATION`은 쓰지 않는다.
- iBeacon 파싱과 판정 규칙(스캔 결과 → 울림 여부)은 Android에 의존하지 않는 함수로 분리해 단위 테스트를 쓴다.
- Android 14 이상에서는 `canUseFullScreenIntent()`를 확인하고, 꺼져 있으면 설정 화면으로 안내한다.
- 다음 울릴 시각 계산은 Android에 의존하지 않는 함수로 분리해 단위 테스트를 쓴다.

### NFC (A: 형식·등록·인텐트, B: 알람 화면 읽기)
- 태그 형식은 MIME `application/vnd.sleepalarm.tag` + UTF-8 `종류:UUID`다. MIME, 형식, **DB 등록 여부**가 모두 맞을 때만 인정한다.
- 침대·기상 태그는 앱이 꺼져 있어도 열리도록 `MainActivity`에서 `NDEF_DISCOVERED` 인텐트로 받는다. `onCreate`와 `onNewIntent`를 모두 처리하고, 처리한 인텐트는 다시 처리하지 않는다.
- 알람 화면(`AlarmActivity`)은 `enableReaderMode()`로 읽는다. 콜백은 메인 스레드가 아니다.
- 잠금 상태에서는 NFC가 읽히지 않을 수 있으므로 `requestDismissKeyguard()`로 잠금 해제를 유도한다. 그동안 소리는 멈추지 않는다.
- 태그 형식 파싱·생성은 Android에 의존하지 않는 함수로 분리해 단위 테스트를 쓴다.

### 수면 기록·통계 (A)
- 기록은 기상한 날짜(기기 시간대)에 속한다. 기록 없는 날은 평균에서 뺀다.
- 통계 계산(기간별 평균, 자정 넘김, 같은 날 여러 기록)은 Android에 의존하지 않는 함수로 분리해 단위 테스트를 쓴다.
- 목표 취침 알림은 `setExactAndAllowWhileIdle()`로 예약하고, 받으면 다음 날로 다시 예약한다. `SLEEPING`이면 알림을 보내지 않는다.

### 권한
- 권한이 거부되거나 NFC·블루투스·위치가 꺼져 있어도 앱이 종료되면 안 된다. 이유와 설정 이동 버튼을 보여 준다.
- Lint 경고를 없애려고 `@SuppressLint("MissingPermission")`만 붙이지 않는다. 실제로 권한을 확인한다.

## 완료 확인

1. `./gradlew assembleDebug`가 성공해야 한다. 계산·파싱 로직을 고쳤다면 단위 테스트도 통과해야 한다.
2. NFC, 잠금 화면 알람, 재부팅은 실물 폰에서만 확인할 수 있다. 직접 확인하지 않은 것을 "동작한다"고 말하지 않는다.
3. 작업이 끝나면 **바꾼 내용**, **빌드·테스트 결과**, **폰에서 사람이 확인할 순서**를 짧게 알려 준다.

## Git

- `main`에 직접 커밋하거나 push하지 않는다. 기능마다 브랜치에서 작업하고 PR로 합친다.
- 커밋 형식: `feat:`, `fix:`, `chore:`, `docs:` + 한국어 설명
- 커밋과 push는 사용자가 요청할 때만 한다. 강제 push와 `git reset --hard`는 하지 않는다.
- `local.properties`, 키스토어, API 키는 커밋하지 않는다.
