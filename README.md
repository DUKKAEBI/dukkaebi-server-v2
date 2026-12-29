# dukkaebi-server-v2

DUKKAEBI 백엔드 저장소입니다. 루트 Gradle 빌드 하나로 빌드합니다.

| 경로 | 역할 |
| --- | --- |
| [gateway](gateway/README.md) | 라우팅, JWT 검증, CORS (8080) |
| [auth-service](auth-service/README.md) | 인증과 사용자 (8088, gRPC 9090) |
| [common](common/README.md) | 공유 모듈과 `dukkaebi-contracts` |
| `judge-worker` | 채점 워커 자리 (구현 전) |

## 로컬 실행

JDK 21, Bash, OpenSSL, Docker Compose 2.23.1 이상이 필요합니다. Docker를 켜고 저장소 루트에서 실행합니다.

```bash
./setup.sh                    # 처음 한 번, .env와 .local/jwt.key 생성
docker compose up -d --wait   # PostgreSQL, Redis, RabbitMQ, Mailpit
```

앱은 IntelliJ의 `Auth Service`, `Gateway` 실행 구성으로 켜거나, 터미널 두 개에서 실행합니다.

```bash
./gradlew :auth-service:bootRun --args='--spring.profiles.active=local,rabbitmq'
./gradlew :gateway:bootRun
```

```bash
curl -i http://127.0.0.1:8080/actuator/health      # 200
curl -i http://127.0.0.1:8080/api/v1/users/me      # 로그인 전 401
docker compose down                                # 종료 (데이터 유지, -v는 삭제)
```

- 메일: [Mailpit](http://127.0.0.1:8025), RabbitMQ: [관리 화면](http://127.0.0.1:15672)
- Compose와 두 앱의 `local` 프로필이 루트 `.env`를 함께 읽습니다. 따옴표 없이 `KEY=value` 형식으로 작성하세요. 각 앱의 작업 디렉터리는 해당 모듈 폴더입니다.
- Auth는 `REDIS_AUTH_PASSWORD`, Gateway는 `REDIS_READER_PASSWORD`를 사용합니다. JWT 서명 키는 Auth가 `.local/jwt.key`에서 읽습니다.
- `.env`를 수정한 뒤에는 해당 앱을 재시작하세요. 미들웨어 포트 등 Compose 설정도 바뀌었다면 먼저 Compose를 다시 올리세요. 기존 DB와 RabbitMQ 계정의 비밀번호는 별도로 변경해야 합니다.

## 빌드와 테스트

```bash
./gradlew spotlessApply           # 포맷
./gradlew spotlessCheck build     # 전체 검사 (setup 불필요)
docker build -f auth-service/Dockerfile .
docker build -f gateway/Dockerfile .
```

`AuthFlowTest`는 `AUTH_TEST_DB_*`, `AUTH_TEST_REDIS_PORT`가 없으면 건너뜁니다. 데이터를 쓰므로 개발 스택을 지정하지 마세요. [CI](.github/workflows/ci.yml)는 전용 PostgreSQL 17, Redis 7.4를 사용합니다.

## 협업 (2인)

- `feat/…`, `fix/…`, `chore/…` 브랜치, Conventional Commits.
- 다른 한 명이 리뷰하고 CI 통과 후 Squash merge합니다.
- `common`이나 계약을 바꾸면 사용하는 서비스까지 같은 PR에서 고칩니다.
- 의존성 업데이트는 [Renovate](renovate.json)가 PR로 만듭니다. 자동 병합하지 않습니다.

## 비밀값

`.env*`, `*.key`, `.local/`은 커밋하지 않습니다. 비밀번호를 `.run`, 문서, 로그에 넣지 마세요.
