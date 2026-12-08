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
    <header class="shop-heading"><h1>입양 준비와 첫 14일</h1><p>입양 전 준비 사항과 날짜별 돌봄 계획을 확인하세요.</p></header>
    <p><a href="<c:url value='/adopt/photo'/>">집 사진 단계로 돌아가기</a></p>
    <c:if test="${not empty animal.imagePath}">
        <c:url var="animalImageUrl" value="${animal.imagePath}"/>
        <img class="care-plan-animal" src="<c:out value='${animalImageUrl}'/>" alt="">
    </c:if>
    <%@ include file="../catalog/IncludeBreedNames.jspf"%>
    <p><strong><c:out value="${empty breedNames[animal.product.productId] ? animal.product.name : breedNames[animal.product.productId]}"/></strong>의 첫 14일 양육 계획입니다. 선택한 동물의 승인 자료를 날짜별로 정리했으며, 입력한 생활 조건에 따라 내용이 달라지지는 않습니다.</p>

    <c:choose>
        <c:when test="${carePlanState eq 'SUCCEEDED'}">
            <h2>입양 전 준비 사항</h2>
            <ul>
                <c:forEach var="item" items="${preparation}"><li><c:set var="idMark" value="(${animal.product.productId}). "/><c:out value="${fn:contains(item, idMark) ? fn:substringAfter(item, idMark) : item}"/></li></c:forEach>
            </ul>
            <h2>입양 후 1~14일 양육 계획</h2>
            <div class="card-grid card-grid--2">
            <c:forEach var="day" items="${days}">
                <section class="care-plan-day">
                    <h3><c:out value="${day.number}"/>일차</h3>
                    <ul>
                        <c:forEach var="action" items="${day.actions}"><li><c:out value="${action}"/></li></c:forEach>
                    </ul>
                </section>
            </c:forEach>
            </div>
            <c:if test="${not empty professionalChecks}">
                <h2>전문가 확인 사항</h2>
                <ul>
                    <c:forEach var="item" items="${professionalChecks}"><li><c:set var="idMark" value="(${animal.product.productId}). "/><c:out value="${fn:contains(item, idMark) ? fn:substringAfter(item, idMark) : item}"/></li></c:forEach>
                </ul>
            </c:if>
            <p>양육 계획은 일반적인 관리 안내입니다. 진단과 처방은 수의사에게 받으세요.</p>
            <%@ include file="HistorySave.jspf"%>
            <details>
                <summary>참고한 자료</summary>
                <dl>
                    <c:forEach var="source" items="${sourceVersions}">
                        <dt>근거 ID · <c:out value="${source.key}"/></dt>
                        <dd>버전 · <c:out value="${source.value}"/></dd>
                    </c:forEach>
                </dl>
            </details>
        </c:when>
        <c:when test="${carePlanState eq 'RUNNING'}">
            <p role="status">양육 계획을 생성하고 있습니다.</p>
            <p><a href="<c:url value='/adopt/care-plan'/>">생성 상태 새로고침</a></p>
        </c:when>
        <c:otherwise>
            <div role="status">
                <c:choose>
                    <c:when test="${carePlanFailure eq 'TIMEOUT'}"><p>응답 시간이 초과되어 양육 계획을 받지 못했습니다.</p></c:when>
                    <c:when test="${carePlanFailure eq 'INVALID_RESPONSE'}"><p>양육 계획의 내용이나 근거를 검증할 수 없어 결과를 표시할 수 없습니다.</p></c:when>
                    <c:when test="${carePlanState eq 'FAILED'}"><p>현재 승인된 근거로 양육 계획을 제공할 수 없습니다.</p></c:when>
                    <c:otherwise><p>아직 생성된 양육 계획이 없습니다.</p></c:otherwise>
                </c:choose>
                <c:if test="${hasApprovedSources eq false}"><p>선택한 동물의 첫 14일 계획에 필요한 승인 자료가 부족합니다.</p></c:if>
                <c:choose>
                    <c:when test="${canGenerate}">
                        <c:url var="generateUrl" value="/adopt/care-plan/generate"/>
                        <form action="${generateUrl}" method="post" onsubmit="var b=this.querySelector('button[type=submit]'); if(b.disabled){return false;} b.disabled=true;">
                            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                            <input type="hidden" name="revision" value="<c:out value='${revision}'/>">
                            <input type="hidden" name="failedRequestId" value="<c:out value='${failedRequestId}'/>">
                            <button type="submit"><c:choose><c:when test="${carePlanState eq 'FAILED'}">양육 계획 다시 시도</c:when><c:otherwise>양육 계획 생성</c:otherwise></c:choose></button>
                        </form>
                    </c:when>
                    <c:otherwise><p>현재 양육 계획을 생성할 수 없습니다. 준비물과 예상 비용은 확인할 수 있습니다.</p></c:otherwise>
                </c:choose>
            </div>
        </c:otherwise>
    </c:choose>
    <p><a class="Button" href="<c:url value='/adopt/supplies'/>">필수 준비물 및 예상 비용 확인</a></p>
</main>

<%@ include file="../common/IncludeBottom.jsp"%>
