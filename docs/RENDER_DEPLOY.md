<!-- 파일 개요: Render(웹·AI 서버) + Neon(DB) 무료 임시 배포 절차. 시연용 임시 공개 전용 -->

# Render 무료 임시 배포

- 목적: 맥이 꺼져 있어도 접속 가능한 시연용 임시 공개
- 구성: Render 웹 서비스 1개(Tomcat 웹 + FastAPI + 암호 문지기를 한 이미지에 포함) + Neon PostgreSQL
- 범위 제한: 가상 시연 데이터 전용, 실제 개인정보·카드 번호 입력 금지

```mermaid
flowchart LR
  B[브라우저] -->|HTTPS + 암호| G[문지기 :PORT]
  subgraph Render 컨테이너
    G --> T[Tomcat :8080]
    T -->|127.0.0.1| A[FastAPI :8000]
  end
  T -->|JDBC SSL| N[(Neon PostgreSQL)]
  A --> O[OpenAI]
```

- AI 서버는 컨테이너 내부 주소(127.0.0.1)에만 열려 외부에서 직접 호출 불가
- 문지기: 접속 암호, `/jpetstore` 외 경로 차단, AI 호출 하루 횟수 제한(기본 50회)

## 1. Neon DB 준비

1. [Neon](https://neon.tech) 가입(카드 불필요) 후 프로젝트 생성
2. 연결 문자열(`postgresql://사용자:암호@호스트/DB?sslmode=require`)을 셸 변수로만 저장. 채팅·파일·저장소에 붙여 넣지 않음

```bash
export NEON_URL='postgresql://...'   # 직접 입력
docker run --rm -v "$PWD/src/main/resources/database:/sql:ro" postgres:16 \
  psql -X -v ON_ERROR_STOP=1 "$NEON_URL" -f /sql/jpetstore-postgresql-demo-all.sql
```

- 빈 DB에서만 실행. 이미 JPetStore 테이블이 있으면 변경 없이 중단
- Render에 넣을 DB 주소·사용자 확인(암호는 출력하지 않음, Neon 화면에서 복사)

```bash
python3 -c "import os,urllib.parse as u;p=u.urlparse(os.environ['NEON_URL']);print('JPETSTORE_DB_URL = jdbc:postgresql://%s%s?sslmode=require'%(p.hostname,p.path));print('JPETSTORE_DB_USER =',p.username)"
```

## 2. Render 웹 서비스

1. [Render](https://render.com) 가입(GitHub 로그인) 후 New → **Blueprint** → 저장소 `SWE-3/jpetstore-6` 연결(조직 저장소는 소유자 승인 필요)
2. 저장소 루트의 `render.yaml`이 서비스 설정(Docker, Free, 상태 확인 경로)을 자동 적용
3. 입력창이 뜨는 환경변수 6개를 채우고 Apply. 수동 생성 시 Language Docker, Dockerfile Path `Dockerfile.render`, Instance Type Free, Health Check Path `/healthz`
4. 환경변수(Render 화면에서 직접 입력)

| 이름 | 값 |
| --- | --- |
| `GATE_PASSWORD` | 접속 암호(직접 정함) |
| `JPETSTORE_DB_URL` | `jdbc:postgresql://호스트/DB?sslmode=require` |
| `JPETSTORE_DB_USER` | Neon 사용자 |
| `JPETSTORE_DB_PASSWORD` | Neon 암호 |
| `OPENAI_API_KEY` | OpenAI 키 |
| `OPENAI_MODEL` | `fastapi/.env`와 같은 텍스트 모델명 |

- 선택: `GATE_USER`(기본 `jpet`), `AI_DAILY_LIMIT`(기본 50), `OPENAI_IMAGE_QUALITY`

## 3. 제한 사항

- 15분 동안 접속이 없으면 서비스가 잠들고 다음 접속에 약 1분 소요
- 메모리 512MB에서 Java·Python·문지기가 함께 동작하므로 부족하면 재시작될 수 있음
- AI 호출 횟수는 컨테이너 메모리 보관, 재시작 시 초기화
- Render 무료 요청 제한 시간 안에 끝나지 않는 사진 합성은 실패할 수 있음
- 사용 후 Render에서 서비스 삭제, Neon 프로젝트 삭제 권장
