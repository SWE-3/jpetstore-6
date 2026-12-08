<%--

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

--%>
<%@ page pageEncoding="UTF-8"%>
<%@ taglib uri="http://java.sun.com/jsp/jstl/functions" prefix="fn"%>
<%@ include file="../common/IncludeTop.jsp"%>
<main id="Catalog" class="adopt-content care-plan wide-page" lang="ko">
<p><a href="<c:url value='/adopt/history'/>">입양 결과 보관함</a></p>
<%@ include file="../catalog/IncludeBreedNames.jspf"%>
<c:set var="categoryNames" value="${{'FISH':'물고기','DOGS':'강아지','REPTILES':'파충류','CATS':'고양이','BIRDS':'새'}}"/>
<h1><c:out value="${empty breedNames[snapshot.selectedAnimalId] ? result.animalName : breedNames[snapshot.selectedAnimalId]}"/> 입양 결과</h1>
<p role="status"><c:out value="${historyNotice}"/></p>
<p class="history-date"><fmt:formatDate value="${result.savedAt}" pattern="yyyy년 M월 d일 HH:mm"/>에 저장한 결과입니다.</p>
<c:set var="c" value="${snapshot.conditions}"/>
<fmt:parseNumber var="minutes" value="${c.careMinutes}" integerOnly="true"/>
<fmt:parseNumber var="hours" value="${(minutes - minutes % 60) / 60}" integerOnly="true"/>
<section class="result-summary${empty result.imageType ? ' result-summary--text' : ''}">
<c:if test="${not empty result.imageType}">
<figure><img src="<c:url value='/adopt/history/${result.id}/image'/>" alt="저장에 동의한 가상 합성 결과"><figcaption>가상 합성 이미지이며 실제 크기·사육 적합성과 다를 수 있습니다.</figcaption></figure>
</c:if>
<div>
<h2>이런 생활 환경이었습니다</h2>
<p><strong><c:out value="${c.space}"/></strong>(가로 <fmt:formatNumber value="${c.width}" maxFractionDigits="2"/><c:out value="${c.unit}"/> × 세로 <fmt:formatNumber value="${c.depth}" maxFractionDigits="2"/><c:out value="${c.unit}"/>)에서
<strong>하루 <c:if test="${hours gt 0}">${hours}시간</c:if><c:if test="${minutes % 60 gt 0 or hours eq 0}"> ${minutes % 60}분</c:if></strong> 돌볼 수 있고,
산책은 <strong>${c.canWalk ? '가능' : '어렵'}</strong>${c.canWalk ? '합니다' : '습니다'}.
<c:choose><c:when test="${c.hasPets}">함께 사는 반려동물이 있습니다<c:if test="${not empty c.petKinds}">(<c:out value="${c.petKinds}"/>)</c:if>.</c:when><c:otherwise>함께 사는 반려동물은 없습니다.</c:otherwise></c:choose></p>
<c:if test="${not empty c.preferredCategoryIds}"><p>좋아하는 종류: <c:forEach var="choice" varStatus="item" items="${c.preferredCategoryIds}"><c:if test="${not item.first}">, </c:if><c:out value="${empty categoryNames[choice] ? choice : categoryNames[choice]}"/></c:forEach></p></c:if>
<c:if test="${not empty c.preferredAnimalIds}"><p>마음에 둔 동물: <c:forEach var="choice" varStatus="item" items="${c.preferredAnimalIds}"><c:if test="${not item.first}">, </c:if><c:out value="${empty breedNames[choice] ? choice : breedNames[choice]}"/></c:forEach></p></c:if>
<c:if test="${not empty c.excludedAnimalIds}"><p>제외한 동물: <c:forEach var="choice" varStatus="item" items="${c.excludedAnimalIds}"><c:if test="${not item.first}">, </c:if><c:out value="${empty breedNames[choice] ? choice : breedNames[choice]}"/></c:forEach></p></c:if>
<c:if test="${not empty c.additionalConditions}"><p>추가로 알려 준 내용: <c:out value="${c.additionalConditions}"/></p></c:if>
<c:if test="${empty result.imageType}"><p>합성 이미지는 보관하지 않았습니다.</p></c:if>
</div>
</section>
<h2>저장 당시 추천 동물</h2>
<details><summary>추천 목록 펼치기</summary>
<div class="card-grid card-grid--3">
<c:forEach var="animal" items="${snapshot.recommendations}">
<section class="upload-card">
<h3><c:out value="${empty breedNames[animal.id] ? animal.name : breedNames[animal.id]}"/> <c:if test="${animal.id eq snapshot.selectedAnimalId}">(최종 선택)</c:if>
</h3>
<ul>
<c:forEach var="entry" items="${animal.matchedConditions}"><li><c:out value="${entry}"/></li>
</c:forEach>
</ul><p><c:out value="${animal.evidence}"/></p><p><c:out value="${animal.caution}"/></p><p><c:out value="${animal.reason}"/></p>
<ul>
<c:forEach var="entry" items="${animal.cautions}"><li><c:out value="${entry}"/></li>
</c:forEach>
</ul><details class="source-details"><summary>근거</summary><p><c:out value="${animal.sourceId}"/> · <c:out value="${animal.sourceVersion}"/></p>
<c:forEach var="src" items="${animal.explanationSources}"><p>근거 <c:out value="${src.key}"/> · 버전 <c:out value="${src.value}"/></p>
</c:forEach></details>
</section>
</c:forEach>
</div>
</details>
<h2>입양 전 준비 사항</h2>
<ul>
<c:forEach var="entry" items="${snapshot.plan.preparation}"><li><c:set var="idMark" value="(${snapshot.selectedAnimalId}). "/><c:out value="${fn:contains(entry, idMark) ? fn:substringAfter(entry, idMark) : entry}"/></li>
</c:forEach>
</ul>
<h2>첫 14일 양육 계획</h2>
<div class="card-grid card-grid--2">
<c:forEach var="day" items="${snapshot.plan.days}">
<section class="care-plan-day">
<h3><c:out value="${day.number}"/>일차</h3>
<ul>
<c:forEach var="entry" items="${day.actions}"><li><c:out value="${entry}"/></li>
</c:forEach>
</ul>
</section>
</c:forEach>
</div>
<h3>전문가 확인 사항</h3>
<ul>
<c:forEach var="entry" items="${snapshot.plan.professionalChecks}"><li><c:set var="idMark" value="(${snapshot.selectedAnimalId}). "/><c:out value="${fn:contains(entry, idMark) ? fn:substringAfter(entry, idMark) : entry}"/></li>
</c:forEach>
</ul>
<details class="source-details"><summary>참고한 자료</summary>
<c:forEach var="src" items="${snapshot.plan.sourceVersions}"><p>근거 <c:out value="${src.key}"/> · 버전 <c:out value="${src.value}"/></p>
</c:forEach>
</details>
<h2>관련 준비물과 현재 상품 정보</h2><p>가격·재고·판매 상태는 조회 시점 기준입니다.</p>
<c:if test="${empty snapshot.supplies}"><p>저장된 준비물 참조가 없습니다.</p></c:if>
<div class="card-grid card-grid--3">
<c:forEach var="s" items="${snapshot.supplies}">
<section class="upload-card">
<h3><c:out value="${s.name}"/>
</h3><p><c:out value="${s.specification}"/></p>
<c:choose>
<c:when test="${empty s.status}">연결된 상품을 확인할 수 없습니다.</c:when>
<c:otherwise>현재 단가 <c:choose><c:when test="${s.price ne null}"><fmt:formatNumber value="${s.price}" pattern="#,##0"/>원</c:when><c:otherwise>미확인</c:otherwise></c:choose> · 재고 <c:out value="${s.stock}" default="미확인"/> · ${s.status eq 'SELLABLE' ? '판매 가능' : s.status eq 'NOT_FOR_SALE' ? '판매 불가' : '판매 상태 미확인'}</c:otherwise>
</c:choose>
</section>
</c:forEach>
</div>
<%@ include file="HistoryDelete.jspf"%>
</main>
<%@ include file="../common/IncludeBottom.jsp"%>
