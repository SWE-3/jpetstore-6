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
<main id="Catalog" class="adopt-content care-plan" lang="ko">
<p><a href="<c:url value='/adopt/history'/>">입양 결과 보관함</a></p>
<%@ include file="../catalog/IncludeBreedNames.jspf"%>
<c:set var="categoryNames" value="${{'FISH':'물고기','DOGS':'강아지','REPTILES':'파충류','CATS':'고양이','BIRDS':'새'}}"/>
<h1><c:out value="${empty breedNames[snapshot.selectedAnimalId] ? result.animalName : breedNames[snapshot.selectedAnimalId]}"/> 입양 결과</h1>
<p role="status"><c:out value="${historyNotice}"/></p>
<p>저장일 <fmt:formatDate value="${result.savedAt}" pattern="yyyy-MM-dd HH:mm"/> · 계획 생성 시각
<fmt:parseDate var="generated" value="${fn:substring(snapshot.generatedAt, 0, 19)}" pattern="yyyy-MM-dd'T'HH:mm:ss" timeZone="UTC"/>
<fmt:formatDate value="${generated}" pattern="yyyy-MM-dd HH:mm"/></p>
<h2>저장 당시 생활 조건</h2>
<dl>
<dt>생활 공간</dt><dd><c:out value="${snapshot.conditions.space}"/></dd>
<dt>가로</dt><dd><c:out value="${snapshot.conditions.width}"/></dd>
<dt>세로</dt><dd><c:out value="${snapshot.conditions.depth}"/></dd>
<dt>치수 단위</dt><dd><c:out value="${snapshot.conditions.unit}"/></dd>
<dt>하루 돌봄 시간(분)</dt><dd><c:out value="${snapshot.conditions.careMinutes}"/></dd>
<dt>함께 사는 반려동물</dt><dd><c:out value="${snapshot.conditions.petKinds}"/></dd>
<dt>선호 카테고리</dt><dd><c:if test="${empty snapshot.conditions.preferredCategoryIds}">없음</c:if>
<c:forEach var="choice" varStatus="item" items="${snapshot.conditions.preferredCategoryIds}"><c:if test="${not item.first}">, </c:if><c:out value="${empty categoryNames[choice] ? choice : categoryNames[choice]}"/></c:forEach></dd>
<dt>선호 동물</dt><dd><c:if test="${empty snapshot.conditions.preferredAnimalIds}">없음</c:if>
<c:forEach var="choice" varStatus="item" items="${snapshot.conditions.preferredAnimalIds}"><c:if test="${not item.first}">, </c:if><c:out value="${empty breedNames[choice] ? choice : breedNames[choice]}"/></c:forEach></dd>
<dt>제외 동물</dt><dd><c:if test="${empty snapshot.conditions.excludedAnimalIds}">없음</c:if>
<c:forEach var="choice" varStatus="item" items="${snapshot.conditions.excludedAnimalIds}"><c:if test="${not item.first}">, </c:if><c:out value="${empty breedNames[choice] ? choice : breedNames[choice]}"/></c:forEach></dd>
<dt>추가 조건</dt><dd><c:out value="${snapshot.conditions.additionalConditions}"/></dd>
<dt>산책 가능</dt><dd>${snapshot.conditions.canWalk ? '예' : '아니요'}</dd>
<dt>기존 반려동물</dt><dd>${snapshot.conditions.hasPets ? '있음' : '없음'}</dd>
</dl>
<h2>저장 당시 추천 동물</h2>
<c:forEach var="animal" items="${snapshot.recommendations}">
<section>
<h3><c:out value="${empty breedNames[animal.id] ? animal.name : breedNames[animal.id]}"/> <c:if test="${animal.id eq snapshot.selectedAnimalId}">(최종 선택)</c:if>
</h3>
<ul>
<c:forEach var="entry" items="${animal.matchedConditions}"><li><c:out value="${entry}"/></li>
</c:forEach>
</ul><p><c:out value="${animal.evidence}"/></p><p><c:out value="${animal.caution}"/></p><p><c:out value="${animal.reason}"/></p>
<ul>
<c:forEach var="entry" items="${animal.cautions}"><li><c:out value="${entry}"/></li>
</c:forEach>
</ul><p><c:out value="${animal.sourceId}"/> · <c:out value="${animal.sourceVersion}"/></p>
<c:forEach var="src" items="${animal.explanationSources}"><p>근거 <c:out value="${src.key}"/> · 버전 <c:out value="${src.value}"/></p>
</c:forEach>
</section>
</c:forEach>
<h2>합성 이미지</h2>
<c:choose>
<c:when test="${not empty result.imageType}"><img style="max-width:100%;height:auto" src="<c:url value='/adopt/history/${result.id}/image'/>" alt="저장에 동의한 가상 합성 결과">
</c:when>
<c:otherwise><p>보관한 합성 이미지가 없습니다.</p>
</c:otherwise>
</c:choose>
<h2>입양 전 준비 사항</h2>
<ul>
<c:forEach var="entry" items="${snapshot.plan.preparation}"><li><c:out value="${entry}"/></li>
</c:forEach>
</ul>
<h2>첫 14일 양육 계획</h2>
<c:forEach var="day" items="${snapshot.plan.days}">
<h3><c:out value="${day.number}"/>일차</h3>
<ul>
<c:forEach var="entry" items="${day.actions}"><li><c:out value="${entry}"/></li>
</c:forEach>
</ul>
</c:forEach>
<h3>전문가 확인 사항</h3>
<ul>
<c:forEach var="entry" items="${snapshot.plan.professionalChecks}"><li><c:out value="${entry}"/></li>
</c:forEach>
</ul>
<c:forEach var="src" items="${snapshot.plan.sourceVersions}"><p>근거 <c:out value="${src.key}"/> · 버전 <c:out value="${src.value}"/></p>
</c:forEach>
<h2>관련 준비물과 현재 상품 정보</h2><p>가격·재고·판매 상태는 조회 시점 기준입니다.</p>
<c:if test="${empty snapshot.supplies}"><p>저장된 준비물 참조가 없습니다.</p></c:if>
<c:forEach var="s" items="${snapshot.supplies}">
<section>
<h3><c:out value="${s.name}"/>
</h3><p><c:out value="${s.specification}"/></p>
<c:choose>
<c:when test="${empty s.status}">연결된 상품을 확인할 수 없습니다.</c:when>
<c:otherwise>현재 단가 <c:choose><c:when test="${s.price ne null}"><fmt:formatNumber value="${s.price}" pattern="#,##0"/>원</c:when><c:otherwise>미확인</c:otherwise></c:choose> · 재고 <c:out value="${s.stock}" default="미확인"/> · ${s.status eq 'SELLABLE' ? '판매 가능' : s.status eq 'NOT_FOR_SALE' ? '판매 불가' : '판매 상태 미확인'}</c:otherwise>
</c:choose>
</section>
</c:forEach>
<%@ include file="HistoryDelete.jspf"%>
</main>
<%@ include file="../common/IncludeBottom.jsp"%>
