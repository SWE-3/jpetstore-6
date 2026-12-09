<!-- 파일 개요: 추천 사육 조건(돌봄 시간·공간·동거·생활 제외 규칙)의 공개 근거 조사 결과와 값 제안. 팀·데이터 담당 검토 전 초안 -->

# 사육 조건 근거 조사 (초안, 2026-12-09)

- 상태: 조사 결과와 제안값 정리. 개 6종 산책·운동 시간, 파충류 3종·조류 3종·금붕어 바닥면, 물고기 시험값 제거를 시연 SQL에 반영(2026-12-09). 높이·용량·동거 규칙·종 확정은 미반영, 전체가 데이터 담당(이윤호) 검토 전. 아래 "현재" 열은 반영 전 값
- 범위: 시연 승인 20종의 `adopt_care_profile` 값과 `RecommendationService`의 생활 제외 규칙
- 표기: **1차** = 기관 원문에서 수치 확인, **2차** = 기관 자료를 인용한 다른 글 또는 업계·병원 자료, **없음** = 공신력 있는 수치 미발견

## 1. 공통 결론

- 개는 PDSA의 "Minimum exercise (per day)" 항목이 스키마의 `minimum_care_minutes`(최소값)와 의미가 일치. Kennel Club의 "Up to N minutes"는 상한 표현이라 최소값 근거로 부적합
- 고양이·새·물고기·파충류는 "하루 N분" 형태의 공신력 있는 최소 돌봄 시간이 없음. 근거 없는 분 값 대신 0 유지 권장
- 공간 근거는 대부분 가로×세로×**높이** 3차원. 현재 스키마는 `minimum_width_cm`·`minimum_depth_cm`(바닥면)만 있어 높이와 수조 용량(L) 표현 불가
- 동거 근거는 "고양이와 새 분리 사육" 같은 **종 쌍** 단위 권고. 현재 스키마의 `requires_pet_free_home`(다른 동물 전부 불가)으로는 표현 불가하며, 기관 자료도 금지가 아닌 분리 권고

## 2. 1순위: 추천에서 동물을 거르는 값

### 2.1 개 하루 최소 운동 시간

| 동물 | 현재 | 근거 | 제안 |
| --- | --- | --- | --- |
| 래브라도 리트리버 K9-RT-02 | 120 | PDSA 최소 2시간 (1차) | 120 유지 |
| 달마시안 K9-DL-01 | 120 | PDSA 최소 2시간 (1차) | 120 유지 |
| 골든 리트리버 K9-RT-01 | 120 | PDSA 차트 "2 hours +" (2차, Burgess 인용) | 120 유지, PDSA 원문 확인 필요 |
| 불독 K9-BD-01 | 60 | PDSA 최소 1시간 (1차), Kennel Club 최대 1시간 | 30에서 60으로 상향 반영 |
| 치와와 K9-CW-01 | 30 | PDSA 차트 "30 minutes +" (2차), Kennel Club 최대 30분 | 30 유지, PDSA 원문 확인 필요 |
| 푸들 K9-PO-02 | 60 | PDSA 항목 공란. 스탠더드 1~2시간(Petplan, 2차), 토이 약 1시간(Purina UK) | 품종(스탠더드·미니어처·토이) 확정 후 결정. 스탠더드면 60 |

### 2.2 고양이·새·물고기·파충류 하루 돌봄 시간

| 분류 | 조사 결과 | 제안 |
| --- | --- | --- |
| 고양이 | iCatCare 막대 장난감 놀이 하루 최소 5분. 30~60분은 비전문 매체 수치 | 0 유지, 놀이 권장은 양육 계획 문구로 |
| 새 | 사육장 밖 시간 권고가 자료마다 2시간(PetMD, 왕관앵무)~6시간(RSPCA UK 일반 조류, 2차 인용)으로 상이 | 0 유지, 조류 수의사 확인 필요 |
| 물고기·파충류 | 분 단위 권고 없음. 매일 상태 확인·주기적 수질·온도 관리 형태 | 0 유지 |

### 2.3 물고기 값 출처 (코이 60, 금붕어 61, 엔젤피시 60·50×40)

- 세 행 모두 `source_id = 'fixture'`. 금붕어 61분은 경계값 시험용으로 추정, 실제 근거 없음
- 물고기 돌봄 시간의 공신력 있는 근거가 없으므로 **0으로 변경 또는 시험 자료와 분리** 권장
- 주의: JPetStore의 FI-SW-01 Angelfish 설명은 "Salt Water fish from Australia"(해수어). 담수 엔젤피시(Pterophyllum scalare)와 해수 엔젤피시는 필요 수조가 크게 달라 종 확정 필요

### 2.4 필요한 사육 공간

현재 스키마로 넣을 수 있는 값은 바닥면(가로×세로)뿐. 높이·용량은 근거 문구(`evidence_summary`)에만 기재 가능.

| 동물 | 근거 최소 크기 | 출처 | 바닥면 제안 |
| --- | --- | --- | --- |
| 비어디드 드래곤 RP-BD-01 | 120(길이)×60(폭)×60(높이) cm | RSPCA UK (1차) | 120×60 |
| 레오파드 게코 RP-LG-01 | 60(길이)×30(깊이)×40(높이) cm | RSPCA UK 케어시트 (1차) | 60×30 |
| 크레스티드 게코 RP-CG-01 | 45(폭)×45(깊이)×60(높이) cm | RSPCA UK·RVC (1차) | 45×45, 높이 표현 불가 |
| 베타 FI-BT-01 | 15 L 이상, 20 L 권장 | RSPCA Australia (1차) | 용량 기준이라 cm 환산 보류 |
| 금붕어 FI-FW-02 | 수조 45×30×30 cm 초과, 마리당 약 60 L | RSPCA UK (1차) | 45×30 이상, 마릿수 따라 증가 |
| 코이 FI-FW-01 | 연못 4,500 L 이상, 깊이 약 1 m | OFI 연관 Pond Fish 자료 (2차) | 실내 수조 부적합, 연못 보유 조건 필요 |
| 엔젤피시(담수 가정) FI-SW-01 | 100~150 L, 길이 약 90 cm, 높이 45~50 cm | 업계·애호가 자료 (2차) | 종 확정 전 보류 |
| 사랑앵무·카나리아 | 30×30×60 cm | VCA 병원 (2차) | 30×30 |
| 왕관앵무 AV-CT-01 | 60×60×90 cm | VCA 병원 (2차) | 60×60 |
| 개·고양이 | 사육장 치수 개념 없음 | — | 비움 |

- RSPCA의 조류 원칙: 날개를 펴도 벽에 닿지 않고 꼬리가 바닥에 닿지 않는 크기, 높이는 몸길이의 3배 이상(RSPCA NSW)

### 2.5 다른 반려동물과 함께 키우기

| 대상 | 조사 결과 | 제안 |
| --- | --- | --- |
| 새 + 고양이·개 | RSPCA Australia: 다른 동물과 떨어진 곳에 사육장 배치 권고. 고양이와 분리는 비전문 매체 권고 | 제외가 아닌 주의 문구 |
| 물고기·파충류 + 다른 동물 | 공신력 있는 동거 금지 근거 미발견 | 제외하지 않음 |

- 종 쌍 규칙("고양이가 있으면 새 불가")이 필요하면 생활 조건 입력(보유 동물 분류)과 스키마 변경 필요. FR-01 입력 계약 변경이라 프론트·백엔드 협의 대상

## 3. 2순위: 임시 생활 제외 규칙

| 규칙 | 조사 결과 | 제안 |
| --- | --- | --- |
| 알레르기 → 개·고양이·새 제외 | ACAAI: "non-allergenic" 개·고양이 품종 없음. AAAAI: 저알레르기 품종도 알레르겐 수치 차이 없음 | **푸들 포함 제외 유지**가 근거와 일치 |
| 5세 미만 아이 → 파충류 제외 | CDC: 5세 미만은 파충류·양서류와 그 사육 환경 접촉 금지 (1차) | 유지 |
| 〃 물고기·새 | CDC 계열 자료: 수조 물에도 살모넬라 가능, 성인이 장갑 끼고 청소. 앵무류는 앵무병 주의 (2차·구버전 자료) | 제외 대신 주의 문구, CDC 최신 원문 확인 필요 |
| 조용한 환경 → 개·새 제외 | 사랑앵무·카나리아는 조용한 편, 왕관앵무는 한 단계 큼 (업계 자료, 측정값 없음). 고양이·레오파드 게코 소음 근거 없음 | 분류 단위 대신 종 단위 판단 검토. 공신력 있는 근거 부족으로 현 규칙 유지 후 표시 문구로 임시 기준 명시 |

## 4. 결정 필요 항목

1. ~~불독 30 → 60분 상향~~ 시연 SQL 반영
2. 푸들 품종 확정
3. ~~물고기 fixture 값(60·61분, 50×40cm)~~ 시연 SQL에서 제한 없음으로 복원. 테스트 fixture는 유지
4. FI-SW-01 엔젤피시 담수·해수 확정
5. 파충류·조류 공간 값 반영 여부, 높이·용량 컬럼 추가 여부(스키마 변경)
6. 종 쌍 동거 규칙 도입 여부(입력 계약·스키마 변경)

## 5. 출처

- PDSA Labrador: https://www.pdsa.org.uk/pet-help-and-advice/looking-after-your-pet/puppies-dogs/large-dogs/labrador-retriever
- PDSA Dalmatian: https://pdsa.org.uk/pet-help-and-advice/looking-after-your-pet/puppies-dogs/large-dogs/dalmatian
- PDSA Bulldog: https://www.pdsa.org.uk/pet-help-and-advice/looking-after-your-pet/puppies-dogs/medium-dogs/bulldog
- PDSA Poodle: https://www.pdsa.org.uk/pet-help-and-advice/looking-after-your-pet/puppies-dogs/large-dogs/poodle
- Burgess (PDSA 차트 인용): https://www.burgesspetcare.com/blog/dogs/how-often-should-i-walk-my-dog/
- Kennel Club Chihuahua: https://thekennelclub.org.uk/search/breeds-a-to-z/breeds/toy/chihuahua-smooth-coat
- Petplan 운동량: https://www.petplan.co.uk/pdf/dog-daily-exercise.pdf
- Purina UK Toy Poodle: https://www.purina.co.uk/find-a-pet/dog-breeds/poodle-toy
- PDSA 고양이 운동: https://www.pdsa.org.uk/pet-help-and-advice/looking-after-your-pet/kittens-cats/exercise-for-your-cat
- RSPCA 비어디드 드래곤: https://rspca.org.uk/adviceandwelfare/pets/other/beardeddragon
- RSPCA 레오파드 게코: https://www.rspca.org.uk/documents/1494939/0/Leopard%2BGecko%2BCare%2BSheet%2B%28PDF%2B379KB%29.pdf
- RSPCA 크레스티드 게코: https://www.rspca.org.uk/adviceandwelfare/pets/other/crestedgecko
- RVC 크레스티드 게코: https://www.rvc.ac.uk/Media/Default/Beaumont%20Sainsbury%20Animal%20Hospital/EXOTICS/Animal%20Care%20Factsheets/Crested%20gecko%20care%202024%20jh.pdf
- RSPCA Australia 베타: https://kb.rspca.org.au/knowledge-base/how-should-i-care-for-my-siamese-fighting-fish/
- RSPCA UK 수조: https://www.rspca.org.uk/adviceandwelfare/pets/fish/environment
- OFI Pond Fish: https://ornamentalfish.org/wp-content/uploads/Pond-Fish-Sept-2022.pdf
- Seriously Fish 엔젤피시: https://seriouslyfish.com/species/pterophyllum-scalare
- VCA 소형 조류 사육장: https://vcahospitals.com/know-your-pet/housing-small-birds
- RSPCA Australia 조류 사육장: https://kb.rspca.org.au/knowledge-base/what-kind-of-enclosure-does-my-bird-need/
- RSPCA Australia 조류 배치: https://kb.rspca.org.au/knowledge-base/where-should-i-keep-my-birds/
- PetMD 왕관앵무: https://www.petmd.com/bird/cockatiel-care-sheet
- ACAAI 저알레르기 개: https://acaai.org/resources/connect/ask-allergist/hypoallergenic-dogs
- AAAAI 개 알레르기 오해: https://www.aaaai.org/tools-for-the-public/conditions-library/allergies/dog-myths
- CDC 파충류·양서류: https://www.cdc.gov/healthy-pets/about/reptiles-and-amphibians.html
- CDC 고위험군: https://www.cdc.gov/healthy-pets/risk-factors/index.html
- Chewy 조류 소음: https://www.chewy.com/education/bird/health-and-wellness/pet-bird-noise-101
