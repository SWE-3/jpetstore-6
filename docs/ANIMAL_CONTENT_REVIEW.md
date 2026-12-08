# 동물 소개·돌봄 데이터 편집 (2026-12-08)

PRD FR-05의 동물별 관리 구분과 첫 14일 적응 안내에 맞춰 기존 초안을 수정했다. 공개 자료와 기본 특징을 대조한 편집 작업이며 수의학적 검토·운영 승인 완료를 뜻하지 않는다.

## 변경 사항

- 일반 사육 후보 20개의 프로필 요약과 화면 소개를 같은 문구로 보완했다. 품종·종의 특징과 필요한 관리를 설명하고 성격·건강을 보장하지 않는다. 랙돌의 털은 반장모로 표현했다.
- 비단잉어·금붕어·베타의 준비 문서에서 해수 관리 문장을 제거했다.
- 크레스티드 게코의 식단·3일차 먹이 점검은 배합식만으로 구성하는 것으로 읽히지 않게 수정했다. 인용한 RSPCA는 배합식을 다양한 식단의 일부로 설명한다. 제품의 완전사료 여부·급여 구성은 제품 표시·기존 식단·개체 상태를 확인해야 하며 이 수정으로 모든 제품에 동일한 식단이나 보충량을 정하지 않는다.
- 336개 `daily_action`에 **매일 기본 관리**와 **오늘 추가 점검**을 구분했다. 기존 FastAPI가 `daily_action`만 응답해도 반복 관리가 빠지지 않는다. 날짜 배치는 편집 예시이며 진료·접종·검역 종료일의 근거가 아니다. 이상 징후를 해당 일차까지 기다리지 않도록 안내한다.
- 486개 돌봄 문서의 `source_review_status`를 `pending`으로 맞췄다. 출처 목록의 37개는 검토 대기이고, 나머지 2개의 용품 분류 확인은 임상 검토가 아니다. 페이지 열람·문장별 근거 확인·전문 검토·운영 승인을 구분한다.
- `prepare_adoption_data.py`와 `prepare_demo_supply_catalog.py`로 파생 SQL의 문서 참조 해시도 갱신했다. 가격·재고·상품 매핑·승인 로직은 그대로이며 기존 DB의 승인 버전을 자동 갱신하지 않는다.

엔젤피시·이구아나·아마존앵무·핀치의 정확한 종은 이번에 확정하지 않았다. 기존 프로필·소개·종 확인 문서와 적용 대상 조건을 보존한다. 해당 동물의 날짜별 안내에도 공통 일정 설명은 적용하지만 종별 수치나 식단을 새로 확정하지 않는다. 타이거샤크·방울뱀의 일반 가정 사육 추천 제외도 유지한다.

## 소개 편집 참고 자료

아래는 기본 특징 대조에 사용한 자료이며 모든 문장의 임상 근거나 실제 판매 개체의 조사 기록은 아니다. 예방·건강관리의 기존 출처와 검토 대기 상태는 `rag-data/source_registry.json`에 유지한다.

| 상품 ID | 참고 자료 |
| --- | --- |
| FI-FW-01 | [OATA 비단잉어·연못](https://ornamentalfish.org/what-we-do/advice-information/care-sheets/caresheets-coldwater-fish/how-to-look-after-pond-fish/) |
| FI-FW-02 | [OATA 금붕어](https://ornamentalfish.org/what-we-do/advice-information/care-sheets/caresheets-coldwater-fish/how-to-look-after-goldfish-in-an-aquarium-fishtank/) |
| FI-BT-01 | [OATA 베타](https://ornamentalfish.org/what-we-do/advice-information/care-sheets/caresheets-tropical-freshwater-fish/how-to-look-after-siamese-fighting-fish-bettas/) |
| K9-BD-01 | [AKC 불도그](https://www.akc.org/dog-breeds/bulldog/), [ACVS 단두종 호흡](https://www.acvs.org/small-animal/brachycephalic-syndrome/) |
| K9-PO-02 | [AKC 푸들](https://www.akc.org/dog-breeds/poodle-standard/) |
| K9-DL-01 | [AKC 달마시안](https://www.akc.org/dog-breeds/dalmatian/) |
| K9-RT-01 | [AKC 골든 리트리버](https://www.akc.org/dog-breeds/golden-retriever/) |
| K9-RT-02 | [AKC 래브라도 리트리버](https://www.akc.org/dog-breeds/labrador-retriever/) |
| K9-CW-01 | [AKC 치와와](https://www.akc.org/dog-breeds/chihuahua/) |
| FL-DSH-01 | [CFA 맹크스](https://cfa.org/breed/manx/) |
| FL-DLH-02 | [CFA 페르시안](https://cfa.org/breed/persian/) |
| FL-RB-01 | [CFA 러시안 블루](https://cfa.org/breed/russian-blue/) |
| FL-RD-01 | [CFA 랙돌](https://cfa.org/breed/ragdoll/) |
| FL-MC-01 | [CFA 메인쿤](https://cfa.org/breed/maine-coon-cat/) |
| RP-LG-01 | [RSPCA 레오파드 게코](https://www.rspca.org.uk/adviceandwelfare/pets/other/leopardgecko) |
| RP-CG-01 | [RSPCA 크레스티드 게코](https://www.rspca.org.uk/adviceandwelfare/pets/other/crestedgecko) |
| RP-BD-01 | [RSPCA 비어디드 드래곤](https://www.rspca.org.uk/documents/1494939/0/Bearded%20Dragon%20Care%20Sheet%20%28PDF%20350KB%29.pdf/151bb6df-1c35-a484-6de8-bffed4985abf?t=1556100899951) |
| AV-BG-01 | [Lafeber 사랑앵무](https://lafeber.com/pet-birds/species/budgie-parakeet/) |
| AV-CT-01 | [Lafeber 왕관앵무](https://lafeber.com/pet-birds/species/cockatiel/) |
| AV-CN-01 | [Lafeber 카나리아](https://lafeber.com/pet-birds/species/canary/) |

## RAG 적재와 갱신

1. 개발용 검색 실험은 기존 JSONL 두 파일을 사용할 수 있다. 운영 검색에는 검토·승인된 동물과 문서 버전만 공급한다. 기본 데이터의 합성 정책·비교·시연 카탈로그를 운영 양육 지식으로 일괄 승인하지 않는다. 평가 질문·검증 보고서는 색인에서 제외한다.
2. DB에서 읽는 환경은 대상 DB를 확인하고 `postgresql_rag_seed.sql`, `jpetstore_first14_rag_seed.sql`을 순서대로 재적용한다. 두 SQL은 같은 ID의 문서와 프로필을 갱신하므로 팀원이 직접 편집한 자료는 먼저 비교하고 보존한다. 앱 시작 시 자동 적용하지 않는다.
3. 본문 수정으로 `content_sha256`이 바뀐다. 기존 `adopt_care_source`의 승인 버전과 다르면 Java 조회가 제외한다. 문서 검토 후 기존 승인 데이터 가이드에 따라 새 버전을 승인하며 이전 승인을 자동 승계하지 않는다.
4. 벡터 검색 환경은 변경 문서의 기존 벡터를 ID로 교체하고 동물·주제·일차·승인 버전 필터를 유지한다. SQL 적용으로 임베딩이 갱신되지는 않는다. 모델·저장소 선정과 실제 인덱스 갱신은 이번 편집 범위 밖이다.
5. SQL 변경 후 `python3 scripts/test_rag_database.py`로 격리 DB 검증 보고서를 다시 만든다. 이후 `python3 scripts/validate_rag_data.py --self-test --refresh`로 정합성을 검사하고 검토한 파일 해시를 갱신한다. 구조 검증 통과를 전문 검토 완료로 해석하지 않는다.

실제 가격·재고·판매 승인, 개체별 진료 이력과 추천 사육 조건은 변경하지 않는다. 초안 표시와 `verified_for_production=false`, `clinical_review_status=pending`을 유지한다.

## 검증 결과

- 격리 PostgreSQL: 시드 2회 적용 후 626개 문서 유지, JSONL 및 프로필 일치, 기존 상품·옵션·재고 보존, 필수 상품 누락 시 원자적 거절 확인. 승인 대기 SQL도 2회 적용해 근거 486개·용품 관계 184개 유지, 참조 해시 일치와 미승인 상태 보존 확인.
- 정적 검사: SQL·JSONL·해시·용품 근거 참조 정상, 잘못된 데이터 11개 사례 거절.
- Java 단위·Mapper·Service·Controller 테스트 186개 및 FastAPI 양육 계획 테스트 11개 통과.
- FastAPI `rag` 모드에서 일반 사육 후보 20개를 테스트 승인 입력으로 조회해 280개 일차 응답에 반복 관리와 추가 점검이 함께 포함되는 것을 확인. 실제 DB 승인을 변경한 검증이 아니다.
- 임베딩 생성·벡터 검색 품질 평가·수의학적 전문 검토는 미실행이다.
