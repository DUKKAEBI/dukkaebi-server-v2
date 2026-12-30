# auth-service

포트 8088에서 인증과 사용자 정보를 함께 관리합니다. 회원가입은 이메일 인증 증명을 소모하고 계정을 만드는 작업을 한 트랜잭션으로 처리합니다. 회원의 기본키는 `Long`입니다. API의 `id`는 이 값의 JSON 숫자이고, JWT의 `sub`는 같은 값의 문자열입니다.

[SecurityConfig](src/main/java/com/ducami/auth/infra/security/config/SecurityConfig.java)에서 JWT 필터 체인을 구성하고 [PathConfig](src/main/java/com/ducami/auth/infra/security/config/PathConfig.java)에서 HTTP 메서드별 공개 경로와 역할을 선언합니다. JWT 검증과 오류 응답은 `common-security`를 사용합니다. 공통 모듈은 루트의 [common](../common/README.md) 소스를 사용합니다.

## 실행

Java 21, PostgreSQL의 서비스 전용 DB와 계정, Redis 7.4 이상 단일 인스턴스, SMTP 서버가 필요합니다. 처음 한 번 `./setup.sh`를 실행하고 `docker compose up -d`로 로컬 구성을 시작합니다. 자세한 순서는 [루트 README](../README.md)를 따릅니다. 로컬 SMTP 기본 주소는 `localhost:1025`입니다. 운영에서는 인증과 STARTTLS를 사용하는 SMTP 서버, 발신 주소, HTTPS 비밀번호 재설정 화면 주소를 설정합니다.

`HEXPIRE`로 로그인별 만료 시각을 관리하고 여러 키를 한 Lua 스크립트에서 변경하므로 현재 구성은 Redis Cluster를 지원하지 않습니다.

## JWT 서명 키와 검증 흐름

로컬 서명 키는 루트의 `.local/jwt.key` 한 곳에서 관리합니다. 준비 방법은 [루트 README](../README.md)를 따릅니다.

| 실행 방식 | 키를 읽는 경로 |
| --- | --- |
| 로컬 실행 | 작업 디렉터리는 `auth-service` 모듈입니다. `JWT_PRIVATE_KEY`가 없으면 `local` 프로필의 기본 경로를 읽습니다. |
| 운영 환경 | 운영 프로필을 명시하고 배포 환경의 비밀 저장소에서 Base64 PKCS#8 개인키를 `JWT_PRIVATE_KEY`로 공급합니다. |

`JWT_PRIVATE_KEY`를 명시하면 [application-local.yml](src/main/resources/application-local.yml)의 기본 경로보다 우선합니다. Auth가 키 파일을 읽을 수 없으면 시작에 실패합니다. 키를 교체한 뒤에는 Auth를 재시작하세요.

1. **시작** · [JwtProperties](src/main/java/com/ducami/auth/infra/security/config/JwtProperties.java)가 발급자, 개인키, 1초 이상의 유효 기간을 검사합니다. [JwtConfig](src/main/java/com/ducami/auth/infra/security/config/JwtConfig.java)는 Base64로 저장한 PKCS#8 개인키를 읽고 대응하는 공개키를 구성합니다. `kid`는 공개키로 계산하므로 같은 키를 읽으면 재시작 후에도 같습니다. Base64는 인코딩이므로 키 파일과 환경변수는 비밀로 관리합니다.
2. **발급** · 로그인과 재발급 시 [JwtProvider](src/main/java/com/ducami/auth/infra/security/jwt/JwtProvider.java)가 토큰 내용을 구성합니다. `JwtEncoder`가 개인키로 RS256 서명을 하고 헤더에 `kid`를 넣습니다. 같은 키로 발급한 토큰들의 `kid`는 같고 토큰마다 `jti`는 다릅니다.
3. **검증** · Auth는 메모리에 있는 공개키로 서명을 검증합니다. Gateway는 Auth의 `GET /.well-known/jwks.json`에서 받은 공개키 중 `kid`에 맞는 키를 사용합니다. 서명과 클레임이 유효하면 로그인 상태와 권한을 확인합니다. 각 서비스에서 `JWT_ISSUER`를 동일하게 설정합니다.

현재 Auth는 공개키를 한 개만 제공합니다. 키가 바뀌면 새 키로는 이전 서명을 검증할 수 없습니다. 반대로 키가 같아도 만료되거나 폐기된 로그인은 거부합니다.

### Auth 실행

[루트 README](../README.md)의 준비를 마친 뒤 IntelliJ의 `Auth Service` 실행 구성을 사용합니다. 작업 디렉터리는 `auth-service`이고 프로필은 `local,rabbitmq`입니다. Gateway는 별도의 `Gateway` 실행 구성으로 실행합니다.

## 내부 유저 조회 gRPC

`dukkaebi.user.v1.UserService/GetUser`는 숫자 `user_id`를 받아 `user_id`와 `login_id`를 반환합니다. gRPC 메타데이터의 `authorization`에 Bearer access token을 보내면 기존 JWT 검증기가 세션을 확인합니다. 요청 ID는 인증된 본인의 ID와 일치해야 합니다. 로컬 gRPC 서버는 `127.0.0.1:9090`에서 수신하며 포트는 `AUTH_GRPC_PORT`로 바꿀 수 있습니다.

Auth는 `:common:dukkaebi-contracts` 모듈에서 생성된 메시지와 스텁을 가져옵니다. 계약 원본과 코드 생성 설정은 `common/dukkaebi-contracts`에서 관리합니다.

`GetUser`에서 발생하는 `DomainException`은 `common-grpc`의 처리기가 gRPC 상태로 변환합니다.

## 유저 변경 이벤트 발행

`rabbitmq` 프로필에서 이메일 변경이 커밋되면 `common-rabbitmq`가 `dukkaebi.events`에 `user.updated` 버전 2 이벤트를 보냅니다. `data`에는 숫자 `userId`만 담습니다. 기본 실행 구성에는 구독자가 없습니다. 전송 실패는 Auth 로그에 기록되며 이미 커밋된 변경은 유지됩니다.

## HTTP 계약

아래 경로는 게이트웨이의 `/api/v1` 기준입니다. 성공 응답은 `{"success":true,"data":...}`이고, 반환값이 없으면 `data`는 생략합니다. 실패 응답은 `error.code`, 화면용 `error.message`, `error.timestamp`를 포함합니다.

| 메서드와 경로 | 요청 JSON 필드 | 결과 |
| --- | --- | --- |
| POST /auth/availability | field, value | field는 LOGIN_ID, EMAIL 중 하나. data.available |
| POST /auth/email-codes | email | 10분 유효한 코드를 메일로 전송. 재전송하면 이전 코드와 증명이 만료됨 |
| POST /auth/email-codes/verify | email, code | data.verificationToken. 해당 이메일에 한 번 사용할 수 있고 원래 코드 만료 시각까지 유효 |
| POST /auth/sign-up | loginId, password, email, verificationToken, privacyConsent, ageConfirmed | 두 동의 값 모두 true. 가입 성공 201. 로그인은 별도 요청 |
| POST /auth/sign-in | loginId 또는 email 중 하나와 password | data.accessToken, data.refreshToken |
| POST /auth/refresh | token | token은 refresh token. 성공 시 두 토큰 모두 교체 |
| POST /auth/logout | 없음. Bearer 인증 | 현재 기기 세션 폐기 |
| POST /auth/login-id-recovery | email | 해당 계정이 있으면 이메일로 아이디 전송 |
| POST /auth/password-reset-requests | loginId, email | 일치하면 30분 유효한 일회용 링크 전송. 재요청하면 이전 링크 만료 |
| POST /auth/password-resets | token, newPassword | 비밀번호 재설정 및 모든 세션 폐기 |
| GET /users/me | Bearer 인증 | id, loginId, email, roles, createdAt, updatedAt. 기존 클라이언트용 role도 포함 |
| PATCH /users/me/email | email, verificationToken | 새 이메일 인증 후 변경 |
| PATCH /users/me/password | currentPassword, newPassword | 현재 기기를 제외한 세션 폐기 |
| DELETE /users/me | password | 비밀번호 재확인 후 개인정보와 모든 세션 삭제 |

`/users/me` 아래 요청은 모두 access token이 필요합니다. 가입 시 아이디 4~20자, 비밀번호 8자 이상을 검사합니다. 아이디는 대소문자를 구분하고 이메일은 소문자로 정규화합니다. 가입 시 `user_roles`에 MEMBER를 배정합니다. 운영자가 같은 회원에게 ADMIN을 추가하면 두 역할이 함께 유지됩니다. `(user_id, role)` 조합은 유일합니다. 탈퇴 후 같은 아이디나 이메일로 가입하면 새 회원 ID를 발급합니다.

### 로그인 요청

프론트는 `POST /api/v1/auth/sign-in`에 선택한 로그인 방식의 필드 하나와 비밀번호를 보냅니다. 사용하지 않는 필드는 생략합니다.

아이디 로그인

```json
{"loginId": "student01", "password": "example-password"}
```

이메일 로그인

```json
{"email": "student01@example.com", "password": "example-password"}
```

아이디에 `@`가 들어갈 수 있어 입력값만으로 로그인 방식을 구분하기 어렵습니다. 한 입력칸을 쓰는 화면에서는 사용자가 선택한 방식에 따라 요청을 만듭니다.

```ts
const body = method === "email"
  ? { email: value.trim(), password }
  : { loginId: value, password }
```

서버는 요청 필드로 조회 대상을 정합니다. 두 필드를 함께 보내거나 둘 다 비어 있으면 `400 INVALID_INPUT`입니다. 사용하지 않는 필드를 빈 문자열로 보내도 거절합니다. 존재하지 않는 계정과 비밀번호 불일치는 모두 `401 CREDENTIALS_INVALID`로 응답합니다. 이메일을 변경한 뒤에는 새 주소로 로그인합니다.

기존 DB는 Auth 시작 시 Flyway V6에서 `users.nickname` 열과 그 값을 삭제합니다. 기존 값을 보관하려면 업그레이드 전에 백업합니다. 회원 ID, 로그인 아이디, 이메일, 비밀번호 해시, 역할은 유지됩니다.

## 토큰과 클라이언트

[TokenService](src/main/java/com/ducami/auth/application/service/TokenService.java)는 로그인과 재발급에서 동일한 발급 로직을 사용합니다. `AccessTokenPort` 구현체인 `JwtProvider`가 Spring `JwtEncoder`와 RS256으로 서명합니다. `JWT_ACCESS_TOKEN_EXPIRATION`의 기본값은 `30m`입니다. JWT에는 `iss`, `aud`(`dukkaebi-api`), `sub`, `sid`, `jti`, `iat`, `exp`, `roles`가 들어갑니다. 재발급은 `sid`를 유지하고 `jti`를 변경합니다. 정상 재발급만으로는 이전 access token을 만료시키지 않습니다.

[RefreshTokenRedisAdapter](src/main/java/com/ducami/auth/adapter/out/redis/RefreshTokenRedisAdapter.java)는 32바이트 난수로 만든 refresh token의 SHA-256 해시만 저장합니다. `REFRESH_TOKEN_EXPIRATION`의 기본값은 `14d`입니다. 발급하거나 교체할 때부터 다시 계산하며 1초 이상의 정수 초 단위로 설정합니다.

| Redis 키 | 데이터 | 읽기 권한 |
| --- | --- | --- |
| `auth:refresh:{userId}` | 로그인별 `sid → 현재 토큰 해시` | Auth |
| `auth:sessions:{userId}` | 로그인별 `sid → 정렬한 역할 목록` | Auth 및 reader |
| `auth:rt:<해시>` | `userId:sid`. 사용한 토큰도 원래 만료 시각까지 재사용 감지에 활용 | Auth |

[재발급 스크립트](src/main/resources/redis/save-refresh-token.lua)가 현재 해시 확인과 새 해시 저장을 한 번에 처리합니다. 이전 토큰의 재사용을 감지하면 해당 `sid`의 access·refresh token을 모두 폐기합니다. 동시 요청 두 개 중 하나가 먼저 성공해도 뒤의 요청이 그 로그인까지 폐기합니다. 다른 기기에는 영향이 없습니다. 로그아웃은 현재 로그인, 비밀번호 변경은 다른 로그인, 재설정과 탈퇴는 모든 로그인을 [폐기합니다](src/main/resources/redis/revoke-refresh-token.lua).

웹에서 여러 요청이 동시에 401을 받으면 같은 로그인에 대해 탭 간에도 진행 중인 재발급 요청 하나를 공유합니다. `POST /api/v1/auth/refresh`에는 만료된 Bearer 헤더를 빼고 `{"token":"..."}`을 보냅니다. 응답의 두 토큰을 함께 저장한 후 대기한 요청을 다시 보냅니다. 재발급이 401이면 재로그인합니다. 권한 부족(403)과 인증 저장소 장애(503) 때는 자동 재발급을 하지 않습니다. 응답을 받지 못한 재발급 요청의 이전 토큰을 무조건 재전송하면 해당 로그인이 폐기될 수 있습니다.

## 이전과 권한 변경

- V4 적용 전의 SQL 로그인은 다시 로그인해야 합니다. 행이 남은 `login_sessions`는 `retired_login_sessions`로 보존하며, 빈 테이블은 삭제합니다. 이전 버전과 새 버전의 인증 경로를 동시에 운영하지 않도록 전환 시점을 맞춥니다.
- V5는 `user_roles`에 행 단위 변경 트리거를 추가합니다. Auth HTTP와 gRPC는 요청마다 현재 DB 역할을 검사합니다. [UserRoleSyncService](src/main/java/com/ducami/auth/application/service/UserRoleSyncService.java)는 변경된 회원을 회당 최대 64명씩 처리하고 1초 후 다시 실행합니다. Gateway에서는 동기화가 끝나야 이전 역할이 차단됩니다. Redis 장애로 처리하지 못한 변경은 다음 실행에서 재시도합니다.
- 역할 변경 시 이전 역할을 담은 access token만 거부합니다. 유효한 refresh token으로 새 역할을 발급받을 수 있습니다. 로그인 자체를 종료하는 작업은 Redis에 즉시 반영됩니다.

## 검증

루트의 `./gradlew spotlessCheck build`로 스타일, 아키텍처, 테스트를 검사합니다. `AuthFlowTest`는 비어 있는 전용 PostgreSQL의 `AUTH_TEST_DB_URL`(JDBC URL), `AUTH_TEST_DB_USER`, `AUTH_TEST_DB_PASSWORD`와 전용 로컬 Redis 7.4 이상의 `AUTH_TEST_REDIS_PORT`를 설정해 실행합니다. 인증이 필요한 테스트 Redis는 `AUTH_TEST_REDIS_USERNAME`과 `AUTH_TEST_REDIS_PASSWORD`도 설정합니다. 테스트는 TTL 조회·수정이 가능한 별도 계정을 사용합니다. CI는 전용 PostgreSQL과 Redis를 시작합니다.
