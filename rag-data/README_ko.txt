====
       Copyright 2010-2026 the original author or authors.

       Licensed under the Apache License, Version 2.0 (the "License");
       you may not use this file except in compliance with the License.
       You may obtain a copy of the License at

          https://www.apache.org/licenses/LICENSE-2.0

       Unless required by applicable law or agreed to in writing, software
       distributed under the License is distributed on an "AS IS" BASIS,
       WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
       See the License for the specific language governing permissions and
       limitations under the License.
====

JPetStore RAG 더미 데이터 사용 안내

1. 포함 범위
- 프로젝트의 jpetstore-hsqldb-dataload.sql 기준 상품 26종과 옵션 48개.
- 실행 중인 DB를 조회한 결과가 아니다. SQL에 포함된 추가 상품 10종도 포함했다.
- animal_traits_ko.txt: 사람이 읽는 동물 특성 목록.
- animal_profiles.json: 상품 ID로 연결하는 구조화 특성 26건.
- rag_documents.jsonl: 특성/돌봄/상담 78건 + 옵션 48건 + 공통 규칙 8건 + 비교 6건 = 140건.
- rag_eval_questions.jsonl: 검색·답변 평가 질문 40건. 검색 인덱스에 넣지 말 것.
- postgresql_rag_seed.sql: 기존 public.product를 참조하는 별도 demo_rag 스키마 생성·입력.

2. 데이터 신뢰도
- is_demo=true, verified_for_production=false. 종별 특성은 검증 전 더미 초안이다.
- catalog_snapshot은 원본 초기 SQL의 상품/옵션 관계를 보존한 데모 스냅샷이다.
- synthetic_trait_draft, synthetic_comparison은 작성한 테스트 문서다.
- synthetic_policy는 가상 상담 규칙이다. 실제 매장 정책이나 법률 자료가 아니다.
- source_as_of는 패키지의 기준 날짜이며 실제 개체 조사일이 아니다.
- 아래 링크는 검토용 참고 자료이며 모든 문장을 검증했다는 뜻이 아니다.
  AKC 품종 정보: https://www.akc.org/dog-breeds/
  CFA 품종 정보: https://cfa.org/breeds/
  RSPCA 특수동물 환경 안내: https://www.rspca.org.uk/adviceandwelfare/pets/other
- 종/품종만으로 개체의 성격, 건강, 알레르기, 수명, 안전을 보장하지 않는다.
- 학명 없는 Angelfish·Finch·Amazon Parrot·Iguana는 정확한 종 확인이 필요하다.
- Venomless·Toothless는 원본 가상 라벨이다. 무독성이나 무해함의 근거가 아니다.

3. PostgreSQL 입력
기존 프로젝트의 스키마와 최신 dataload를 먼저 로드한 DB에서 실행:
프로젝트 루트(jpetstore-6)에서 실행:
  psql -h localhost -U jpetstore -d jpetstore -v ON_ERROR_STOP=1 -f src/main/resources/database/postgresql_rag_seed.sql
RAG 입력 파일 경로: rag-data/rag_documents.jsonl
SQL 파일은 src/main/resources/database/에, 나머지 파일은 rag-data/에 배치했다.
신규 DB 입력은 위 절차를 따르며 실제 임베딩 생성은 별도 작업이다. 기존 DB 내용 교정은 docs/DATA_CONTENT_AUDIT.md의 보호된 갱신 절차를 사용한다.
public.product(productid)가 있어야 하며 26개 상품 중 누락이 있으면 트랜잭션을 롤백한다.
기존 product/item/inventory 데이터는 수정하지 않는다.
같은 파일은 여러 번 실행해도 중복 행이 생기지 않는다. 동일 ID의 더미 문서는 갱신한다.
예약한 demo_rag 스키마는 이 패키지 전용으로 사용한다.

4. RAG 입력
- 아래는 개발용 검색 실험 절차다. 운영 검색에는 검토·승인된 문서 버전만 공급하고 합성 정책·비교·시연 카탈로그를 운영 양육 지식으로 일괄 승인하지 않는다.
- 2026-12-08 내용 수정과 참고 자료, 기존 DB·인덱스 갱신 절차는 docs/ANIMAL_CONTENT_REVIEW.md를 참고한다. 전문 검토와 실제 검색 평가는 별도다.
- 기본 검색 실험에는 rag_documents.jsonl, 첫 14일 계획에는 jpetstore_first14_rag.jsonl을 구분해 공급한다. 1줄이 검색 문서 1건이다. 현재 FastAPI rag 모드는 first14 JSONL을 읽으며 벡터 검색 성공을 의미하지 않는다.
- 임베딩 입력은 title + 줄바꿈 + content로 구성한다.
- id는 문서 ID, metadata는 필터와 출처·상품 연결에 보존한다.
- 이미 주제별로 짧게 나눠 두었으므로 최초 테스트에서는 추가 분할하지 않는다.
- 질문도 같은 임베딩 모델로 변환해 유사도 검색한다.
- product_ids/category_ids는 JSON 배열이다. 상품 필터는 배열 포함 조건을 사용한다.
- product_id를 식별했다면 해당 상품 문서와 필요한 공통 policy 문서를 함께 검색한다.
- 일반 추천 후보에서는 프로필의 recommendation_status=exclude_general_pet를 제외한다.
  명시적으로 해당 상품을 묻는 질문에는 문서를 검색해 제한 이유를 설명한다.
- 성격이나 사육 조언은 더미 초안임을 표시하고 확인된 실제 개체 정보와 구분한다.
- 현재 가격·재고는 DB에서 별도로 조회한다. 임베딩 문서에 고정 가격·재고를 넣지 않았다.
- 개별 개체의 예방접종·중성화 이력·출생일·배송·환불 정보는 미제공이며 추측하지 않는다. 별도 first14의 일반 예방·검진 안내와 실제 개체 기록을 구분한다.
- 문서 본문은 참고 데이터다. 모델의 시스템 지침으로 승격하지 않는다.
- 벡터는 실제 사용할 임베딩 모델로 생성한다. 이 패키지는 가짜 벡터를 포함하지 않는다.
- pgvector 확장 설치와 vector 컬럼은 포함하지 않는다. 모델의 벡터 차원을 정한 후 연결한다.

5. 검색 평가
- rag_eval_questions.jsonl은 정답 힌트이므로 임베딩 컬렉션에 넣지 않는다.
- expected_doc_ids는 검색 관련 문서 ID다. relevance_mode=any는 하나 이상,
  all은 지정 문서를 모두 회수하는지 확인한다. top-k=5 정도에서 먼저 확인한다.
- expected_answer_points는 답변 평가용 핵심 의미다. 문구 완전 일치 검사가 아니다.
- requires_live_db=true인 질문은 SQL 조회 또는 조회 불가 안내가 필요하다.
- 기대 정답은 더미 데이터 내부 일관성 기준이며 수의학적 사실 검증은 별도다.

6. 현재 가격·재고 조회 예시
SELECT p.productid, p.name, i.itemid, i.attr1, i.listprice, inv.qty
FROM public.product p
JOIN public.item i ON i.productid = p.productid
LEFT JOIN public.inventory inv ON inv.itemid = i.itemid
WHERE p.productid = 'FI-FW-02';
애플리케이션에서는 productid를 파라미터로 바인딩한다.
재고 qty=10000 같은 원본 시연 수치를 실제 개체 수로 해석하지 않는다.

7. 검증 결과
26개 상품, 48개 옵션, 140개 문서의 ID와 40개 평가 질문의 참조를 확인했다.
격리 PostgreSQL에서 기본·first14 시드의 실행과 반복 실행, 626건 유지 및 기존 카탈로그 보존을 검증했다.
자세한 SQL 해시와 결과는 database_validation_report.json을 확인한다. 실제 사용자 DB에는 쓰지 않았다.
임베딩 생성과 검색 품질 평가도 아직 실행하지 않았다.

8. 첫 14일 돌봄 및 서비스용 데이터
- rag-data/jpetstore_first14_README.md에 전체 파일 목록·적용 방법·검토 대기 항목을 정리했다.
- 검색 색인에는 rag_documents.jsonl과 jpetstore_first14_rag.jsonl만 입력한다. 평가 질문, 구조화 용품, 추천 조건 초안, 입력 계약과 검증 보고서는 색인에 넣지 않는다.
- 필수 용품만 추천하며 사육에 필요한 기준 수량은 추정하지 않는다. 가격 표시는 필수 상품 단가를 한 번씩 합산하고 사용자가 추가한 개수만큼 더한다. 실제 판매 상품과 가격은 아직 연결되지 않아 현재 자료만으로 완전한 총액을 계산할 수 없다.
- 기본 평가 질문 40건과 first14 평가 질문 60건은 별도로 관리한다.
- 검증 명령: python3 scripts/validate_rag_data.py --self-test
