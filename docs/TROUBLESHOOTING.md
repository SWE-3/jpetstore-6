# 트러블슈팅 기록

AI·FastAPI 연동 작업의 문제와 해결 기록. 새 문제는 이 파일에 추가. 비밀번호·API 키 등 인증 정보 기록 금지.

| 일자 | 증상 | 원인 | 해결 |
| --- | --- | --- | --- |
| 2026-12-08 | Tomcat 500, `role "local_jpet_role" does not exist` | 호스트 PostgreSQL이 `127.0.0.1:5432`·`[::1]:5432` 점유, Docker DB 접속이 호스트로 전달 | 별도 컨테이너 `jpet-postgres`를 `127.0.0.1:55432`로 실행, `.env` URL 변경 |
| 2026-12-08 | 추천 화면에 동물 없음 | `adopt_care_profile` 26건 전부 비활성(승인 값 없음) | 데이터 담당자의 승인 값 필요. 근거 없는 값 입력 금지 |
| 2026-12-08 | OpenAI 401 `expired_secret_key` | API 키 만료 | 키 재발급 |
| 2026-12-08 | 합성 400 `invalid_value`(model) | 계정에서 `gpt-image-1-mini` 사용 불가 | `OPENAI_IMAGE_MODEL=gpt-image-2` 지정 |
| 2026-12-08 | 로컬 Maven OpenRewrite 오류 | JDK 27 사용(프로젝트 기준 21) | `-Drewrite.skip=true -Dlicense.skip=true` 또는 JDK 21 사용 |
| 2026-12-08 | 빌드 후 무관한 파일 변경 | Maven 포매터 자동 적용 | 커밋 전 `git status` 확인, 무관 파일 복원 |
| 2026-12-08 | 삭제한 테스트가 계속 실행 | `target/`의 이전 클래스 잔존 | `mvn clean test` |
| 2026-12-08 | 계약 테스트 설명 요청 503 | `rag` 모드는 설명 모델 없음(의도된 동작) | 설명 계약은 `stub` 서버로 검증 |
| 2026-12-08 | 오류 메시지에 로컬 DB 비밀번호 출력 | `sh -c` 인자로 비밀번호 전달 | 비밀번호 교체, `docker exec -e PGPASSWORD` 방식으로 변경 |
| 2026-12-08 | 개발 DB에서 추천 이후 단계 확인 불가 | 승인된 사육 조건·근거·용품 데이터 부재 | 로컬 개발 DB에만 팀 통합 테스트 fixture와 시연용 가상 용품 적용(화면에 `Fixture only`·`[가상]` 표시). 빈 DB는 `local_jpet_db_empty`로 보관. 실제 데이터 아님, 저장소·운영 반영 금지 |
| 2026-12-08 | 시연용 용품 SQL 실행 거부 | 선택 적용 보호 장치 | 승인된 시연 DB에서만 `SET jpetstore.allow_demo_supplies=on` 후 실행 |
| 2026-12-08 | `master` 갱신 후 로컬 DB의 돌봄 문서 불일치 | 원천 문서·파생 SQL 변경(#62), 시드는 자동 적용되지 않음 | 기존 DB를 `local_jpet_db_old`로 보관하고 최신 SQL로 `local_jpet_db` 재생성 |
