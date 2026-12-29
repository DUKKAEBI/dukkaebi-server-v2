# gateway

[SecurityConfig](src/main/java/com/ducami/gateway/config/SecurityConfig.java)는 전달받은 Bearer 토큰을 검증합니다. [PathConfig](src/main/java/com/ducami/gateway/config/PathConfig.java)는 `/api/v1/**` 요청을 라우팅 단계로 보내고 Gateway 자체의 상태 확인 경로를 GET으로 제한합니다. 등록하지 않은 API는 404를 반환합니다.

- 토큰이 없으면 익명으로 전달합니다. 공개 경로, 역할, 소유권은 해당 서비스가 검사합니다. 예를 들어 로그인하지 않은 `GET /api/v1/users/me` 요청에는 Auth가 401을 반환합니다.
- 유효한 토큰은 원래 Authorization 헤더로 전달합니다. 서비스는 JWT와 로그인 상태를 다시 검증합니다. Gateway는 외부에서 들어온 `X-User-Id`, `X-User-Role`, `X-User-Roles`를 제거합니다. 서비스는 이 헤더들로 사용자를 인증하지 않습니다.
- 유효하지 않은 Bearer 토큰은 공개 API에서도 Gateway에서 거절합니다. 검증에는 Auth의 공개 키, 발급자, 대상 API, 만료 시각과 `common-security`의 공통 클레임 규칙을 사용합니다.

## 라우팅

라우팅은 [application.yml](src/main/resources/application.yml)에 선언합니다. 기본 경로 `/api/v1/auth/**`와 `/api/v1/users/**`를 `AUTH_SERVICE_URL`(기본값 `http://localhost:8088`)로 전달합니다. 기존 경로를 그대로 서비스로 보냅니다. 라우트를 바꾸면 Gateway를 다시 시작하세요. 다른 배포 환경에서는 Spring Cloud Gateway의 라우팅 설정을 별도로 제공합니다.

[RedisJwtAuthenticationConverter](src/main/java/com/ducami/gateway/config/RedisJwtAuthenticationConverter.java)는 JWT 검증 후 Redis의 `auth:sessions:{userId}`에서 `sid`에 해당하는 역할을 비동기로 읽습니다. Auth로 보내는 요청도 같은 검사를 거칩니다. 로그인 폐기와 역할 불일치는 401, 권한 부족은 403, Redis 조회 장애는 503입니다. 로그인 없이 접근 가능한 경로에 Bearer를 보내면 토큰 검증을 수행합니다.

## 로컬 실행

처음 한 번 `./setup.sh`를 실행하고 `docker compose up -d`로 로컬 구성을 시작합니다. 자세한 순서는 [루트 README](../README.md)를 따릅니다.

IntelliJ에서는 `Gateway` 실행 구성을 `local` 프로필로 실행합니다. Auth는 별도의 `Auth Service` 실행 구성을 사용합니다.

검증은 루트에서 `./gradlew :gateway:check :gateway:bootJar`로 합니다. 코드 규칙은 [컨벤션](docs/CONVENTIONS.md)을 참고합니다.

`JWT_ISSUER`는 auth의 발급자 값과 동일하게 설정합니다. 브라우저가 다른 포트에서 실행되면 `GATEWAY_CORS_ORIGINS`에 허용할 프런트 주소를 쉼표로 나열합니다. 로컬 프로필 기본값은 localhost의 5173, 5174 포트입니다. downstream 응답 헤더 대기 시간 기본값은 30초이고 `SPRING_CLOUD_GATEWAY_SERVER_WEBFLUX_HTTPCLIENT_RESPONSETIMEOUT`으로 변경할 수 있습니다.
