# Image Processor

비동기 이미지 처리 서버입니다. 클라이언트의 이미지 처리 요청을 받아 외부 Mock Worker에 위임하고, 처리 결과를 SSE(Server-Sent Events)로 실시간 전달합니다.

---

## 실행 방법

### 요구사항
- Docker
- Docker Compose

### 실행

```bash
docker-compose up --build
```

| 서비스 | 포트 |
|--------|------|
| API 서버 | http://localhost:8080 |
| Swagger UI | http://localhost:8080/swagger-ui/index.html |
| MySQL | localhost:3307 |

### 종료

```bash
docker-compose down
```

볼륨까지 삭제하려면:

```bash
docker-compose down -v
```

---

## API 명세

Swagger UI에서 전체 API 스펙을 확인하고 직접 테스트할 수 있습니다.

| Method | Endpoint | 설명 |
|--------|----------|------|
| POST | /api/jobs | 이미지 처리 요청 |
| GET | /api/jobs/{imageId} | 작업 상태 조회 |
| GET | /api/jobs?username= | 유저별 작업 목록 |
| POST | /api/jobs/{imageId}/retry | 작업 재시도 |
| GET | /api/sse/subscribe/{username} | SSE 구독 |
| DELETE | /api/sse/subscribe/{username} | SSE 구독 해제 |

---

## 설계

### 상태 모델

```
PENDING → PROCESSING → COMPLETED
                     → FAILED
                     → TIMEOUT
                     → SERVER_ERROR
```

| 상태 | 설명 |
|------|------|
| PENDING | 처리 대기 중. Mock Worker 요청 전 |
| PROCESSING | Mock Worker에 요청 완료, 폴링 중 |
| COMPLETED | 처리 완료 |
| FAILED | Mock Worker 처리 실패 |
| TIMEOUT | 폴링 시간 초과 (기본 60초) |
| SERVER_ERROR | 서버 내부 오류 |

**허용되는 상태 전이**

| 현재 상태 | 전이 가능 상태 |
|-----------|----------------|
| PENDING | PROCESSING |
| PROCESSING | COMPLETED, FAILED, TIMEOUT, SERVER_ERROR |
| FAILED | PENDING (재시도) |
| TIMEOUT | PENDING (재시도) |
| SERVER_ERROR | PENDING (재시도) |
| COMPLETED | - (전이 불가) |

**설계 의도**: COMPLETED는 최종 상태로 전이를 허용하지 않습니다. FAILED, TIMEOUT, SERVER_ERROR는 원인에 따라 재시도 전략이 다릅니다.

- `FAILED`: Mock Worker가 처리를 실패한 경우 → 처음부터 재요청
- `TIMEOUT`: 폴링 시간이 초과된 경우 → Mock Worker는 여전히 처리 중일 수 있으므로 기존 mockJobId로 폴링 재개
- `SERVER_ERROR`: 서버 내부 오류 → 처음부터 재요청

---

### 중복 요청 처리

이미지 URL의 SHA-256 해시를 `imageUrlHash`로 사용하여 같은 이미지에 대한 중복 처리를 방지합니다.

- 같은 이미지 URL → 동일한 `imageUrlHash` → 동일한 Image 엔티티 재사용
- 여러 유저가 같은 이미지를 요청해도 Image는 하나, Request는 각각 생성
- 동시 요청으로 인한 중복 저장은 DB 유니크 제약(`image_url_hash` PK)으로 방어

**상태별 중복 요청 처리**

| 상태 | 동작 |
|------|------|
| PENDING | 이벤트 재발행 (이미 대기 중) |
| PROCESSING | 해당 유저에게만 ProcessStarted 이벤트 발송 |
| COMPLETED / FAILED 등 | 현재 상태 그대로 반환 |

**Mock Worker 중복 요청 방지**

폴링은 서버 내부에서만 관리됩니다. 클라이언트가 같은 이미지 URL로 여러 번 요청하더라도 Image 상태가 PENDING이 아닌 경우 Mock Worker에 새로운 요청을 보내지 않습니다.

- PROCESSING 상태: Mock Worker에 이미 요청된 상태이므로 추가 요청 없이 현재 진행 상황만 SSE로 알립니다
- COMPLETED 상태: Mock Worker 요청 없이 기존 결과를 즉시 반환합니다
- PENDING 상태일 때만 Mock Worker에 새로운 요청을 발행합니다

이를 통해 동일한 이미지에 대해 Mock Worker 요청이 중복으로 발생하는 것을 방지합니다.

---

### 외부 시스템 연동 방식

**폴링 방식 선택 이유**

Mock Worker는 처리 완료 시 콜백(Webhook)을 제공하지 않으므로 폴링 방식을 사용합니다.

**폴링 흐름**

```
POST /mock/process → mockJobId 수신
     ↓
GET /mock/process/{mockJobId} 5초 간격으로 폴링
     ↓
COMPLETED / FAILED 수신 시 종료
     ↓
maxAttempts(12회) 초과 시 TIMEOUT 처리
```

**비동기 처리**

Kotlin Coroutine(`Dispatchers.IO`)을 사용하여 폴링을 별도 스레드에서 실행합니다. Spring의 `@EventListener`로 이벤트 기반으로 폴링을 시작합니다.

**API Key 만료 처리**

401 응답 수신 시 API Key를 재발급하고 1회 재시도합니다.

**DB 저장 실패 처리**

폴링 결과 저장 실패 시 최대 3회 재시도합니다 (선형 백오프: 1초, 2초, 3초).

---

### 실패 처리 전략

| 실패 유형 | 처리 방식 |
|-----------|-----------|
| Mock Worker 요청 실패 | SERVER_ERROR 처리 |
| Mock Worker FAILED 응답 | FAILED 처리, 재시도 가능 |
| 폴링 시간 초과 | TIMEOUT 처리, 기존 mockJobId로 재시도 가능 |
| DB 저장 실패 | 최대 3회 재시도 후 실패 시 SERVER_ERROR |
| 서버 내부 오류 | SERVER_ERROR 처리, 재시도 가능 |

클라이언트에 노출되는 오류 메시지는 SERVER_ERROR의 경우 내부 오류 내용을 숨기고 일반적인 메시지만 반환합니다.

---

### 동시 요청 고려 사항

- **Image 중복 저장**: `imageUrlHash` PK 유니크 제약으로 방어. `DataIntegrityViolationException` 발생 시 기존 Image 조회
- **Request 중복 저장**: `(user_id, image_id)` 유니크 제약으로 방어
- **상태 전이 검증**: `canTransitionTo()`로 허용되지 않는 전이 차단

---

### 서버 재시작 시 동작

서버 시작 시 `JobRecoveryRunner`가 미완료 작업을 자동으로 복구합니다.

| 상태 | 복구 방식 |
|------|-----------|
| PENDING | mockJobId 없으면 처음부터 재요청 |
| PROCESSING | mockJobId 있으면 폴링 재개, 없으면 재요청 |
| TIMEOUT | PENDING으로 리셋 후 재시도 |
| SERVER_ERROR | PENDING으로 리셋 후 재시도 |

**데이터 정합성이 깨질 수 있는 지점**

1. `processImage()` 성공 후 `startExecution()` DB 저장 전 서버 다운
    - Mock Worker는 처리 중이지만 DB에는 mockJobId가 없음
    - 재시작 시 처음부터 재요청 → Mock Worker에 중복 요청 가능

2. `completeJob()` DB 저장 전 서버 다운
    - 재시작 시 PROCESSING 상태로 복구되어 폴링 재개
    - Mock Worker가 이미 완료된 경우 다시 COMPLETED 처리됨 (멱등)

3. SSE 이벤트 발행 후 클라이언트 연결 끊김
    - 클라이언트 재연결 시 `loadJobs()`로 최신 상태를 가져와 복구

---

### 처리 보장 모델

**At-Least-Once**

- `JobRecoveryRunner`가 재시작 시 미완료 작업을 재처리하므로 최소 1회 처리를 보장합니다
- Mock Worker에 중복 요청이 발생할 수 있습니다 (위 정합성 지점 1번)
- Exactly-Once를 보장하려면 Mock Worker의 멱등성 보장이 필요하며, 현재 스펙에서는 확인할 수 없습니다

---

### 트래픽 증가 시 병목 가능 지점

1. **폴링 스레드 고갈**: 작업마다 코루틴이 생성되어 폴링합니다. 동시 작업이 매우 많아지면 `Dispatchers.IO` 스레드 풀이 포화될 수 있습니다. 개선 방안으로 별도의 스레드 풀 크기 제한이나 작업 큐 도입을 고려할 수 있습니다.

2. **SSE 연결 유지**: 연결된 클라이언트 수만큼 서버 메모리를 사용합니다. 현재 인메모리 `ConcurrentHashMap`으로 관리하며, 다중 서버 환경에서는 SSE 세션을 공유할 수 없습니다. Redis Pub/Sub 등으로 대체 가능하도록 `SseSessionStore` 인터페이스로 추상화되어 있습니다.

3. **DB 조회**: `findByStatusIn`으로 복구 대상 조회 시 인덱스(`idx_image_status`)를 활용합니다. 작업 수가 많아지면 COMPLETED 상태 레코드가 쌓여 성능에 영향을 줄 수 있으며, 파티셔닝이나 아카이빙을 고려할 수 있습니다.

4. **Mock Worker 응답 지연**: Mock Worker가 느려지면 폴링 코루틴이 장시간 유지됩니다. 현재 maxAttempts로 최대 대기 시간을 제한하고 있습니다.

---

## 기술 스택

| 항목 | 기술 |
|------|------|
| Language | Kotlin 1.9.25 |
| Framework | Spring Boot 3.5.11 |
| Database | MySQL 8.0 |
| ORM | Spring Data JPA |
| Async | Kotlin Coroutines |
| HTTP Client | Spring WebFlux (WebClient) |
| API Docs | SpringDoc OpenAPI (Swagger) |
| Test | JUnit5, MockK, H2 |
| Container | Docker, Docker Compose |

---

## ERD

```
┌─────────────┐       ┌──────────────────────────────────────┐
│    users    │       │                 image                │
│─────────────│       │──────────────────────────────────────│
│ id (PK)     │       │ image_url_hash (PK) VARCHAR(64)      │
│ user_name   │       │ image_url       TEXT                 │
└──────┬──────┘       │ status          ENUM                 │
       │              │ mock_job_id     VARCHAR              │
       │              │ result          TEXT                 │
       │              │ error_message   VARCHAR(500)         │
       │              │ created_at      DATETIME             │
       │              │ updated_at      DATETIME             │
       │              │ completed_at    DATETIME             │
       │              └──────────────┬───────────────────────┘
       │                             │
       │    ┌────────────────────────┘
       │    │
       ▼    ▼
┌──────────────────────────────┐
│           requests           │
│──────────────────────────────│
│ id (PK)       VARCHAR(36)    │
│ user_id (FK)  → users.id     │
│ image_id (FK) → image.image_url_hash │
│ created_at    DATETIME       │
│                              │
│ UNIQUE(user_id, image_id)    │
└──────────────────────────────┘
```

**설계 의도**

- `Image`는 이미지 URL 기준으로 중복 없이 처리 상태를 관리합니다. `image_url_hash`(SHA-256)를 PK로 사용하여 같은 이미지에 대한 중복 저장을 DB 레벨에서 방지합니다.
- `User`는 username 기준으로 생성되며 별도 인증 없이 식별자 역할만 합니다.
- `Request`는 유저와 이미지의 연결 관계를 나타냅니다. 같은 유저가 같은 이미지를 여러 번 요청해도 Request는 하나만 생성됩니다(`UNIQUE` 제약). 여러 유저가 같은 이미지를 요청하면 Image는 하나이지만 Request는 각각 생성되어, 작업 완료 시 모든 요청 유저에게 SSE 이벤트를 발송할 수 있습니다.