# CLAUDE.md

iBeacon과 NFC를 활용한 수면 루틴·강제 기상 안드로이드 앱. 2명이 2일 안에 **시연 가능한 앱**을 만든다.
요구사항과 완료 기준은 `PRD.md`에 있다. 기능을 만들기 전에 해당 항목(F1~F6)을 먼저 읽는다.

## 일하는 방식

- 한국어로 답하고, UI 문구도 한국어로 쓴다. 코드 식별자는 영어로 쓴다.
- 한 번에 기능 하나만 구현한다. 여러 파일을 고칠 때는 먼저 짧은 계획을 보여 준다.
- PRD의 "제외 범위"에 있는 기능은 요청받기 전에는 만들지 않는다.
- 가장 단순한 구현을 고른다. Hilt, 멀티 모듈, UseCase 계층, 새 라이브러리는 도입하지 않는다. 꼭 필요하면 먼저 묻는다.
- 같은 오류를 두 번 고쳐도 해결되지 않으면 멈추고, 원인 후보와 PRD의 대안을 제시한다.
- 요청과 관계없는 리팩터링이나 파일 이동은 하지 않는다.

## 기술 스택

- Kotlin, Jetpack Compose, Material 3, 단일 모듈(`app`)
- minSdk 31. targetSdk, compileSdk, AGP, Kotlin 버전은 프로젝트에 설정된 값을 유지한다.
- Room(KSP), Coroutines/Flow, Android 기본 BLE·NFC·AlarmManager API
- 의존성 버전은 `gradle/libs.versions.toml`에서만 관리한다.
- 패키지: `com.scsa.sleepalarm` (실제 프로젝트의 `namespace`가 다르면 그 값을 따른다)

## 명령어

```bash
./gradlew assembleDebug        # 빌드
./gradlew testDebugUnitTest    # 단위 테스트
./gradlew installDebug         # 연결된 폰에 설치
adb logcat -s SleepAlarm       # 앱 로그 (로그 태그는 모두 "SleepAlarm")
```

Windows에서는 `gradlew.bat`을 쓴다.

## 폴더와 담당

브랜치 이름으로 담당을 판단한다. `feature/beacon*`은 A, `feature/alarm*`은 B다. 다른 브랜치라면 누구 작업인지 묻는다.

| 폴더 | 담당 | 내용 |
|---|---|---|
| `beacon/` | A | 스캔, iBeacon 파싱, 존 판정, `BedtimeService` |
| `data/` | A | Room, `SleepRepository` 구현 |
| `ui/` | A | 홈, 기록 화면 |
| `alarm/` | B | `AlarmScheduler`, `AlarmReceiver`, `AlarmService`, `AlarmActivity` |
| `nfc/` | B | 태그 읽기, 태그 종류 판별 |
| `core/` | 공동 | 상태, 인터페이스, 설정 상수 |

- 상대 담당 폴더는 수정하지 않는다. 필요한 변경은 사용자에게 알려 준다.
- 공동 파일(`core/`, `AndroidManifest.xml`, `MainActivity.kt`, `libs.versions.toml`, `build.gradle.kts`)은 고치기 전에 이유를 말하고 확인을 받는다. 초기 세팅 때는 A가 작성한다.

## 공통 코드 (`core/`)

이 이름과 시그니처를 유지한다.

```kotlin
enum class SleepState { IDLE, BEDTIME_WATCH, SLEEPING, RINGING }
enum class ZoneState { UNKNOWN, INSIDE, OUTSIDE }

interface SleepStateStore {            // SharedPreferences에 저장, 앱이 종료돼도 유지
    val state: StateFlow<SleepState>
    fun set(state: SleepState)
}

interface SleepRepository {            // A 구현, B가 호출
    suspend fun startSleep(at: Instant)
    suspend fun cancelSleep()          // 진행 중인 기록 삭제
    suspend fun finish(alarmAt: Instant, dismissedAt: Instant, success: Boolean)
    fun history(): Flow<List<SleepRecord>>
}

interface AlarmScheduler {             // B 구현
    fun schedule(at: Instant)
    fun cancel()
}

data class SleepRecord(
    val id: Long,
    val startedAt: Instant?,
    val alarmAt: Instant?,
    val dismissedAt: Instant?,
    val success: Boolean?,
)

object AppConfig {
    const val BEACON_UUID = "TODO"     // 실제 비콘 값으로 교체
    const val ENTER_RSSI = -75
    const val EXIT_RSSI = -85
    const val ENTER_COUNT = 3
    const val EXIT_TIMEOUT_MS = 30_000L
    const val WARNING_INTERVAL_MS = 5 * 60_000L
    const val EMERGENCY_DELAY_MS = 10 * 60_000L
    const val NFC_MIME = "application/vnd.sleepalarm.tag"
    const val TAG_BED = "bed"          // NFC #1
    const val TAG_WAKE = "wake"        // NFC #2
}
```

- 객체는 `Application` 클래스에서 만들어 공유한다. 구현이 없는 동안에는 `Fake...` 구현을 쓴다.
- 조정할 수 있는 숫자는 코드 곳곳에 쓰지 말고 `AppConfig`에 둔다.
- 시각은 `Instant`로 다루고 DB에는 epoch millis로 저장한다. 화면에서만 기기 시간대로 바꾼다.

## 반드시 지킬 기술 규칙

### 비콘 (A)
- `BLUETOOTH_SCAN`에 `neverForLocation`을 붙이지 않는다. iBeacon이 결과에서 걸러질 수 있다.
- `BLUETOOTH_SCAN`과 `ACCESS_FINE_LOCATION`(`ACCESS_COARSE_LOCATION`과 함께 요청)이 허용되고 위치 기능이 켜졌는지 확인한 뒤 스캔한다.
- iBeacon은 제조사 ID `0x004C`의 데이터다: `02 15` + UUID 16바이트 + Major 2 + Minor 2 + TxPower 1(부호 있음). Major와 Minor는 big-endian이다.
- 화면이 꺼져도 스캔되도록 `ScanFilter`를 넣는다.
- 화면을 켜고 끌 때마다 스캔을 재시작하지 않는다. 짧은 시간에 반복하면 시스템이 스캔을 막는다.
- `BedtimeService`는 앱이 화면에 보일 때 버튼으로 시작한다. 타입은 `connectedDevice|location`이다.
- `ACTION_SCREEN_ON`은 매니페스트가 아니라 서비스 안에서 등록한다. 현재 화면 상태는 `PowerManager.isInteractive`로 확인한다.
- 파싱과 존 판정은 Android에 의존하지 않는 함수나 클래스로 분리해 단위 테스트를 쓴다.

### 알람 (B)
- 예약은 `AlarmManager.setAlarmClock()`을 쓴다. `WorkManager`나 `Handler`로 대신하지 않는다.
- 흐름은 `AlarmReceiver` → `AlarmService` → 전체 화면 알림 → `AlarmActivity`다.
- 소리는 `AlarmService`에서 `USAGE_ALARM`으로 반복 재생한다. 화면을 닫거나 알림을 지워도 소리는 계속 나야 한다.
- 상태가 `RINGING`일 때 앱을 열면 `AlarmActivity`로 보낸다.
- 비콘, NFC, DB에 오류가 있어도 알람은 울려야 한다. DB 저장에 실패해도 알람 해제는 완료한다.
- Android 14 이상에서는 `canUseFullScreenIntent()`를 확인하고, 꺼져 있으면 설정 화면으로 안내한다.

### NFC (B)
- NFC #1(`bed`)은 앱이 꺼져 있어도 열리도록 `NDEF_DISCOVERED` 인텐트로 받는다. `onCreate`와 `onNewIntent`를 모두 처리한다.
- NFC #2(`wake`)는 `AlarmActivity`에서 `enableReaderMode()`로 읽는다. 콜백은 메인 스레드가 아니다.
- 잠금 상태에서는 NFC가 읽히지 않을 수 있으므로 `requestDismissKeyguard()`로 잠금 해제를 유도한다. 그동안 소리는 멈추지 않는다.
- MIME과 내용이 모두 맞을 때만 인정한다. `bed`나 모르는 태그로는 알람이 꺼지지 않는다.

### 권한
- 권한이 거부되거나 블루투스·위치·NFC가 꺼져 있어도 앱이 종료되면 안 된다. 이유와 설정 이동 버튼을 보여 준다.
- Lint 경고를 없애려고 `@SuppressLint("MissingPermission")`만 붙이지 않는다. 실제로 권한을 확인한다.

## 완료 확인

1. `./gradlew assembleDebug`가 성공해야 한다. 파싱이나 판정 로직을 고쳤다면 단위 테스트도 통과해야 한다.
2. 비콘, NFC, 잠금 화면 알람은 실물 폰에서만 확인할 수 있다. 직접 확인하지 않은 것을 "동작한다"고 말하지 않는다.
3. 작업이 끝나면 **바꾼 내용**, **빌드·테스트 결과**, **폰에서 사람이 확인할 순서**를 짧게 알려 준다.

## Git

- `main`에 직접 커밋하거나 push하지 않는다. 기능마다 브랜치에서 작업하고 PR로 합친다.
- 커밋 형식: `feat:`, `fix:`, `chore:`, `docs:` + 한국어 설명
- 커밋과 push는 사용자가 요청할 때만 한다. 강제 push와 `git reset --hard`는 하지 않는다.
- `local.properties`, 키스토어, API 키는 커밋하지 않는다.
