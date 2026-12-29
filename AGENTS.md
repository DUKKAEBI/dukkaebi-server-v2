# dukkaebi-server-v2 작업 안내

하나의 Git 저장소이고 루트 Gradle 빌드를 사용합니다. 실행과 검증 명령은 [README](README.md)를 따릅니다.

## 구조

- `gateway` (`:gateway`), `auth-service` (`:auth-service`), `judge-worker`
- `common/*` (`:common:<module>`). `project(...)`로 참조하며 패키지를 게시하지 않습니다.
- 로컬 인프라: 루트 `compose.yml`, `setup.sh`. Make, 서비스 레지스트리, 실행 스크립트를 다시 만들지 않습니다. Gateway 경로는 `application.yml`에 둡니다.
- 버전: `gradle/libs.versions.toml`, 루트 `gradle.properties`

## 규칙

- 코드 규칙은 [서비스 컨벤션](auth-service/docs/CONVENTIONS.md), [Gateway 컨벤션](gateway/docs/CONVENTIONS.md)을 따릅니다.
- 서비스는 JWT를 직접 다시 검증합니다. `X-User-*` 헤더로 인증하지 않습니다.
- refresh token은 회전합니다. 무조건 재시도하지 않습니다. 401, 403, 503을 구분해 테스트합니다.
- 변경 후 `./gradlew spotlessCheck build`. 건너뛴 테스트는 보고합니다.
- `AUTH_TEST_*`에 개발 스택을 지정하지 않습니다.
- CI, Renovate 설정은 루트에만 둡니다 (`.github/`, `renovate.json`).
- `.env*`, 키, `.local/`, 토큰을 커밋하거나 출력하지 않습니다. `.env.example`, `.run`, wrapper JAR은 추적합니다.
