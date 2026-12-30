# common

두깨비의 Spring Boot 4.0 서비스가 공유하는 Gradle 모듈입니다.

| 모듈 | 제공하는 기능 |
| --- | --- |
| `common-core` | `BaseResponse`, `ErrorResponse`, 공통 상태 코드와 예외 |
| `common-web` | MVC `ApiResponse`, `GlobalExceptionHandler` 자동 등록 |
| `common-security` | Bearer 추출, JWT 검증과 권한 변환, MVC·WebFlux의 401·403·503 응답 작성 |
| `common-grpc` | gRPC 서버의 `DomainException` 상태 코드 변환 |
| `common-rabbitmq` | RabbitMQ 공통 이벤트 발행, JSON 변환기와 `dukkaebi.events` topic exchange |
| `dukkaebi-contracts` | 서비스 간 gRPC 계약과 생성된 Java 메시지 및 스텁, 공통 이벤트 메시지 계약 |

## 의존성 추가

패키지 게시 없이 모노레포의 소스를 직접 참조합니다. 사용하는 모듈의 `build.gradle.kts`에 필요한 항목을 추가합니다.

```kotlin
dependencies {
    implementation(project(":common:common-core"))
    implementation(project(":common:common-web"))
    implementation(project(":common:common-security"))
}
```

### 유저 조회 gRPC 계약

[`user.proto`](dukkaebi-contracts/src/main/proto/dukkaebi/user/v1/user.proto)의 `dukkaebi.user.v1.UserService/GetUser`는 회원 번호로 `user_id`와 `login_id`를 조회합니다. 기존 응답 필드 번호 2는 재사용하지 않고 `login_id`에 3을 배정했습니다. 루트의 `./gradlew :common:dukkaebi-contracts:build`로 메시지와 스텁을 생성합니다. 제공 서비스는 `UserServiceGrpc.UserServiceImplBase`를 구현하고 호출 서비스는 `UserServiceGrpc`의 스텁을 사용합니다.

의존성은 `implementation(project(":common:dukkaebi-contracts"))`로 선언합니다.

### RabbitMQ 이벤트 메시지 계약

[`EventEnvelope<T>`](dukkaebi-contracts/src/main/java/com/ducami/contracts/event/EventEnvelope.java)는 이벤트 본문을 `data`에 담고, `eventId`(이벤트 ID), `eventType`(이벤트 이름), `version`(계약 버전), `occurredAt`(발생 시각)을 함께 전달하는 Java record입니다.
각 메시지 타입은 `EventSchema`를 구현하고 이벤트 이름과 버전을 정의합니다. Auth는 이메일 변경 시 [`UserUpdate`](dukkaebi-contracts/src/main/java/com/ducami/contracts/user/v2/UserUpdate.java)를 발행합니다. `user.updated` 버전 2의 `data`에는 숫자 `userId`만 들어갑니다.

## 서비스에서 사용하기

각 서비스의 `SecurityConfig`에서 필터 체인을 만들고 `PathConfig` 빈에 HTTP 메서드, 경로, 역할 규칙을 선언합니다. 이 버전의 Common은 필터 체인을 등록하지 않습니다. 기존 서비스를 이전할 때는 먼저 서비스에 두 클래스를 추가하고 공개 경로와 역할을 옮긴 뒤 이전 경로 설정 파일과 import를 제거합니다.

Spring Security Resource Server의 필터가 인증과 SecurityContext를 관리합니다. MVC는 `JwtExtractor`, WebFlux는 `ReactiveJwtExtractor`로 중복 Authorization 헤더를 거부하고 Spring의 Bearer 추출기를 호출합니다. 서비스가 `spring.security.oauth2.resourceserver.jwt`로 발급자와 공개키를 지정하면 Spring Boot의 decoder에 공통 검증기가 적용됩니다. 자체 decoder를 제공하는 Auth는 검증기를 직접 연결합니다.

`JwtTimestampValidator`와 `JwtValidator`는 시간 오차 허용을 0초로 두고 RS256, `aud=dukkaebi-api`, `iat`, `exp`, `jti`, 회원 ID, 로그인 ID, `roles`를 검사합니다. [JwtPayloadParser](common-security/src/main/java/com/ducami/common/security/jwt/JwtPayloadParser.java)가 불변 `JwtPrincipal(userId, sessionId, roles)`을 만듭니다. `DukkaebiJwtAuthenticationConverter`가 각 역할을 `ROLE_` 권한으로 변환합니다. 컨트롤러는 `@AuthenticationPrincipal JwtPrincipal`을 받습니다.

JWT를 검증한 후 서비스에서 로그인 폐기와 역할 변경을 확인합니다. Auth는 HTTP와 gRPC decoder에 로그인 검사를 둡니다. 템플릿은 `spring-boot-starter-data-redis`를 추가하고 [RedisJwtAuthenticationConverter](common-security/src/main/java/com/ducami/common/security/servlet/RedisJwtAuthenticationConverter.java)를 연결합니다. Gateway는 같은 역할을 하는 WebFlux 변환기를 자체 구성합니다. `reader` 계정에는 로그인별 역할을 읽는 권한만 있습니다. 로그인 만료·폐기와 역할 불일치는 401, 권한 부족은 403, 로그인 저장소 장애는 503을 반환합니다.

| 웹 스택 | SecurityConfig에서 연결 | PathConfig에서 선언 |
| --- | --- | --- |
| MVC | `.authorizeHttpRequests(pathConfig::configure)` | `requestMatchers`와 마지막 `anyRequest().authenticated()` |
| WebFlux | `.authorizeExchange(pathConfig::configure)` | `pathMatchers`와 마지막 `anyExchange().authenticated()` |

[Spring Security의 규칙 평가 순서](https://docs.spring.io/spring-security/reference/7.0/servlet/authorization/authorize-http-requests.html)에 따라 범위가 좁은 예외를 넓은 규칙보다 먼저 선언합니다. 공개 경로에는 HTTP 메서드를 명시합니다. 인증 실패와 권한 부족 시에는 `ServletSecurityExceptionHandler` 또는 `ReactiveSecurityExceptionHandler`로 응답합니다. 보안 오류의 시각은 애플리케이션의 `Clock`을 따르며 빈이 없으면 시스템 UTC 시계를 사용합니다. Gateway는 API 요청에 포함된 Bearer 토큰을 검증하고 원본을 전달합니다. 서비스는 토큰과 로그인 상태를 다시 확인하고 공개 경로와 역할을 직접 관리합니다.

## 서비스 간 통신

`common-grpc`를 사용하는 gRPC 서버에서 `DomainException`을 던지면 Spring gRPC가 등록된 처리기를 호출합니다. 예를 들어 HTTP 오류 코드 400은 gRPC `INVALID_ARGUMENT`, 403은 `PERMISSION_DENIED`, 404는 `NOT_FOUND`가 됩니다. 공통 충돌(409)은 `FAILED_PRECONDITION`, 요청 크기 초과(413)와 요청 한도 초과(429)는 `RESOURCE_EXHAUSTED`로 변환합니다. 매핑이 없는 도메인 오류는 `INTERNAL`이며 내부 예외 메시지는 전달하지 않습니다. 구체적인 도메인 의미가 필요한 RPC는 서비스에서 별도로 매핑합니다.

`common-rabbitmq`를 가져오면 Spring Boot가 `RabbitTemplate`과 리스너에 JSON 변환기를 연결합니다. `RabbitEventPublisher.publish(event)`는 이벤트 ID와 발생 시각을 채워 `EventEnvelope`를 만들고, 이벤트 이름을 라우팅 키로 사용해 `dukkaebi.events` topic exchange에 보냅니다. 소비 서비스가 해당 키를 구독할 큐를 정의합니다. Auth에서는 `rabbitmq` 프로필로 `user.updated` 이벤트를 실습할 수 있습니다.

`rabbitmq` 프로필에서 트랜잭션 안의 `ApplicationEventPublisher.publishEvent(event)`에 `EventSchema` 구현체를 넘기면 공통 리스너가 커밋 후 전송합니다. 롤백되거나 활성 트랜잭션이 없으면 전송하지 않습니다.

## 검증

공통 모듈의 API나 계약을 바꾸면 루트에서 `./gradlew spotlessCheck build`로 소비 모듈까지 함께 확인합니다. Spotless는 직접 작성한 Java 소스와 테스트에 적용되며 생성된 gRPC 코드는 제외합니다. CI는 [루트 워크플로](../.github/workflows/ci.yml)에서 실행합니다.
