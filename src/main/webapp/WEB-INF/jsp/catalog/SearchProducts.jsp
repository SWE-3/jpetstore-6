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
<%@ page pageEncoding="UTF-8" %>
<%@ include file="../common/IncludeTop.jsp"%>
<%@ taglib uri="http://java.sun.com/jsp/jstl/functions" prefix="fn" %>

<section id="Catalog" class="shop-page final-page" lang="ko">
    <header class="shop-heading"><h1>상품 검색 결과</h1></header>
    <p><a href="<c:url value='/images/animal-photo-credits.html'/>">동물 대표 사진 출처·종 구분 안내</a></p>
    <c:choose>
        <c:when test="${empty productList}">
            <div class="shop-empty"><h2>검색 결과가 없습니다</h2><p>다른 검색어로 다시 검색해 보세요.</p></div>
        </c:when>
        <c:otherwise>
            <ul class="search-results">
                <c:forEach var="product" items="${productList}">
                    <li><a href="${pageContext.request.contextPath}/catalog/viewProduct?productId=${product.productId}">
                        <c:choose>
                        <c:when test="~{fn:contains(',AV-BG-01,AV-CB-01,AV-CN-01,AV-CT-01,AV-SB-02,FI-BT-01,FI-FW-01,FI-FW-02,FI-SW-01,FI-SW-02,FL-DLH-02,FL-DSH-01,FL-MC-01,FL-RB-01,FL-RD-01,K9-BD-01,K9-CW-01,K9-DL-01,K9-PO-02,K9-RT-01,K9-RT-02,RP-BD-01,RP-CG-01,RP-LG-01,RP-LI-02,RP-SN-01,', fn:concat(fn:concat(',', product.productId), ','))}">
                            <c:url var="pictureUrl" value="/images/breeds/~{product.productId}.jpg" />
                        </c:when>
                        <c:otherwise><c:url var="pictureUrl" value="/images/paw-jpetaidopt.svg" /></c:otherwise>
                    </c:choose>
                    <img class="final-pet-image" src="<c:out value='${pictureUrl}'/>" alt="" loading="lazy" />
                        <strong><c:out value="${product.name}" /></strong><small><c:out value="${product.productId}" /></small><span class="search-description"><c:out value="${fn:contains(product.description, '>') ? fn:substringAfter(product.description, '>') : product.description}" /></span>
                    </a></li>
                </c:forEach>
            </ul>
        </c:otherwise>
    </c:choose>
</section>

<%@ include file="../common/IncludeBottom.jsp"%>
