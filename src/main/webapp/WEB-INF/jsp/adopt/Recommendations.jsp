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

<main id="Catalog" class="adopt-content final-adopt wide-page" lang="ko">
    <header class="shop-heading"><h1>동물 추천</h1><p>추천 이유와 주의사항을 확인한 뒤 함께하고 싶은 동물을 선택하세요.</p></header>
    <c:if test="${not empty adoptNotice}">
        <p role="status"><c:out value="${adoptNotice}"/></p>
    </c:if>
    <p class="muted"><a href="<c:url value='/adopt/conditions'/>">생활 조건 수정</a> · 사진은 대표 예시입니다. <a href="<c:url value='/images/animal-photo-credits.html'/>">사진 출처</a></p>
    <c:choose>
        <c:when test="${empty recommendations.candidates}">
            <div class="shop-empty"><h2>추천할 수 있는 동물이 없습니다</h2><p>생활 조건을 확인하고 다시 요청할 수 있습니다.</p></div>
            <c:if test="${not empty recommendations.reasons}">
                <ul>
                    <c:forEach var="reason" items="${recommendations.reasons}">
                        <li><c:out value="${reason}"/></li>
                    </c:forEach>
                </ul>
            </c:if>
        </c:when>
        <c:otherwise>
            <c:if test="${recommendations.total gt fn:length(recommendations.candidates)}">
                <p class="muted">조건에 맞는 <c:out value="${recommendations.total}"/>마리 중 <c:out value="${fn:length(recommendations.candidates)}"/>마리를 보여 드립니다. 끌리는 동물 종류를 고르면 먼저 보여 드려요.</p>
            </c:if>
            <c:url var="selectAnimalUrl" value="/adopt/recommendations/select"/>
            <div class="card-grid card-grid--3">
            <c:forEach var="candidate" items="${recommendations.candidates}">
                <article class="final-result">
                    <c:set var="product" value="${candidate.product}" />
                    <%@ include file="../catalog/IncludeBreedPresentation.jspf" %>
                    <h2><c:out value="${breedLabel}"/></h2>
                    <img class="final-pet-image" src="<c:out value='${breedImageUrl}'/>" alt="" loading="lazy" />
                    <h3>충족한 생활 조건
                        <span class="info-tip" tabindex="0" role="button" aria-label="참고 정보 보기" aria-describedby="evidence-${candidate.product.productId}">i
                            <span class="info-tip-body" role="tooltip" id="evidence-${candidate.product.productId}"><c:out value="${candidate.evidence}"/></span>
                        </span>
                    </h3>
                    <ul class="condition-chips">
                        <c:forEach var="condition" items="${candidate.matchedConditions}">
                            <li><c:out value="${condition}"/></li>
                        </c:forEach>
                    </ul>
                    <p class="muted"><c:out value="${candidate.caution}"/></p>
                    <%-- Only publish results validated for the current recommendation flow. --%>
                    <c:set var="explanation" value="${requestScope.recommendationExplanations[candidate.product.productId]}"/>
                    <c:if test="${not empty explanation}">
                        <section class="adopt-recommendation-explanation">
                            <c:choose>
                                <c:when test="${fn:startsWith(explanation.reason, '[임시 응답]')}">
                                    <h3>AI 설명 테스트 응답</h3>
                                    <p>화면 검증용 임시 응답입니다.</p>
                                </c:when>
                                <c:otherwise><h3>AI 추천 이유</h3></c:otherwise>
                            </c:choose>
                            <p><c:out value="${explanation.reason}"/></p>
                            <c:if test="${not empty explanation.cautions}">
                                <h4>AI 주의사항</h4>
                                <ul>
                                    <c:forEach var="caution" items="${explanation.cautions}">
                                        <li><c:out value="${caution}"/></li>
                                    </c:forEach>
                                </ul>
                            </c:if>
                            <details class="source-details">
                                <summary>참고한 자료</summary>
                                <ul>
                                    <c:forEach var="source" items="${explanation.sourceVersions}">
                                        <li>근거 ID <c:out value="${source.key}"/> · 버전 <c:out value="${source.value}"/></li>
                                    </c:forEach>
                                </ul>
                            </details>
                        </section>
                    </c:if>
                    <c:choose>
                        <c:when test="${selectedAnimalId eq candidate.product.productId}">
                            <p role="status">선택한 동물</p>
                            <a href="<c:url value='/adopt/photo'/>">집 사진 단계로 이동</a>
                        </c:when>
                        <c:otherwise>
                            <form method="post" action="${selectAnimalUrl}">
                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                                <input type="hidden" name="revision" value="<c:out value='${flowRevision}'/>">
                                <input type="hidden" name="animalId" value="<c:out value='${candidate.product.productId}'/>">
                                <button type="submit">동물 선택</button>
                            </form>
                        </c:otherwise>
                    </c:choose>
                </article>
            </c:forEach>
            </div>
        </c:otherwise>
    </c:choose>
</main>

<%@ include file="../common/IncludeBottom.jsp"%>
