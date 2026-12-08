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
<%@ include file="../common/IncludeTop.jsp"%>
<main id="Catalog" class="adopt-content" lang="ko">
<%@ include file="../catalog/IncludeBreedNames.jspf"%>
<h1>입양 결과 보관함</h1>
<p role="status"><c:out value="${historyNotice}"/></p>
<c:choose>
<c:when test="${not empty historyError}"><p role="alert"><c:out value="${historyError}"/></p><p><a href="<c:url value='/adopt/history'/>">보관함으로</a> · <a href="<c:url value='/adopt/care-plan'/>">양육 계획으로</a></p>
</c:when>
<c:when test="${empty rows}"><p>이 페이지에 저장된 입양 결과가 없습니다.</p>
</c:when>
<c:otherwise>
<ul>
<c:forEach var="result" items="${rows}"><li><a href="<c:url value='/adopt/history/${result.id}'/>"><c:out value="${empty breedNames[result.animalId] ? result.animalName : breedNames[result.animalId]}"/> 상세 보기</a> · <fmt:formatDate value="${result.savedAt}" pattern="yyyy-MM-dd HH:mm"/>
<%@ include file="HistoryDelete.jspf"%></li>
</c:forEach>
</ul>
</c:otherwise>
</c:choose>
<c:if test="${pageNumber gt 1}"><a href="?page=${pageNumber - 1}">이전 페이지</a></c:if>
<c:if test="${more}"><a href="?page=${pageNumber + 1}">다음 페이지</a></c:if>
</main>
<%@ include file="../common/IncludeBottom.jsp"%>
