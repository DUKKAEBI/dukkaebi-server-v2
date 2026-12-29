# Gateway 컨벤션

Gateway는 라우팅 전용(Spring Cloud Gateway WebFlux)이라 헥사고날 규칙 대신 ArchUnit `GatewayArchitectureTest`를 적용합니다. API, 설정, 코드 스타일, Git 규칙은 [서비스 컨벤션](../../auth-service/docs/CONVENTIONS.md)의 6, 8, 9절을 따릅니다.

## 인증 전달

Gateway는 전달받은 Bearer 토큰을 검증하고 원본을 전달합니다. 토큰이 없으면 익명으로 전달합니다. 각 서비스가 JWT와 로그인 상태를 다시 검증하고 공개 경로, 역할, 소유권을 검사합니다. `X-User-*` 헤더는 인증에 사용하지 않습니다.

## 오류 응답

게이트웨이가 대상 서비스의 호스트 이름을 확인할 수 없거나 연결이 거부되면 HTTP 503과 아래 본문을 반환한다. 대상 서비스의 응답 헤더를 제한 시간(기본 30초) 안에 받지 못하면 HTTP 504와 오류 코드 `GATEWAY_TIMEOUT`을 반환한다. 두 경우 모두 `error.timestamp`는 UTC 시각이며, 값이 없는 `data`와 `detail`은 생략한다.

```json
{
  "success": false,
  "error": {
    "code": "SERVICE_UNAVAILABLE",
    "message": "요청한 서비스에 연결할 수 없습니다.",
    "timestamp": "2026-11-30T00:00:00Z"
  }
}
```

대상 서비스가 직접 보낸 성공·오류 응답은 해당 HTTP 상태와 본문을 그대로 전달한다.
