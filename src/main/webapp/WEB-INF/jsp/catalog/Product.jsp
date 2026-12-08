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
<%@ taglib uri="http://java.sun.com/jsp/jstl/functions" prefix="fn"%>
<%@ include file="IncludeAnimalCategories.jspf"%>
<%@ include file="IncludeBreedPresentation.jspf"%>
<c:url var="categoryUrl" value="/catalog/viewCategory"><c:param name="categoryId" value="${product.categoryId}" /></c:url>

<div id="Catalog" class="shop-page" lang="ko">
    <nav class="shop-path" aria-label="현재 위치">
        <a href="${pageContext.request.contextPath}/catalog">홈</a>
        <a href="${pageContext.request.contextPath}/catalog#animal-categories">동물 살펴보기</a>
        <a href="<c:out value='${categoryUrl}'/>"><c:out value="${empty animalCategories[product.categoryId] ? product.categoryId : animalCategories[product.categoryId]}" /></a>
        <span aria-current="page"><c:out value="${breedLabel}" /></span>
    </nav>
    <div class="shop-feature">
        <figure>
            <%@ include file="IncludeBreedImage.jspf"%>
            <figcaption class="shop-image-note">동물 종류를 소개하기 위한 대표 사진 · <a href="<c:url value='/images/animal-photo-credits.html'/>">사진 출처·종 구분 안내</a></figcaption>
        </figure>
        <div class="shop-feature-copy">
            <h1><c:out value="${breedLabel}" /></h1>
            <c:if test="${not empty breedNames[product.productId]}"><p lang="en"><c:out value="${product.name}" /></p></c:if>
            <dl class="shop-meta">
                <div><dt>상품 번호</dt><dd><c:out value="${product.productId}" /></dd></div>

            </dl>
            <c:set var="descriptionStart" value="${fn:startsWith(product.description, '<image ') or fn:startsWith(product.description, '<img ') ? fn:indexOf(product.description, '>') + 1 : 0}" />
            <%@ include file="IncludeAnimalIntroduction.jspf"%>
            <c:if test="${empty animalIntroductions[product.productId] and not empty product.description}"><p class="shop-description"><c:out value="${fn:trim(fn:substring(product.description, descriptionStart, fn:length(product.description)))}" /></p></c:if>
        </div>
    </div>
    <section class="shop-section" aria-labelledby="sale-items-title">
        <h2 id="sale-items-title">판매 품목</h2>
        <c:choose>
            <c:when test="${empty itemList}"><p>현재 표시할 판매 품목이 없습니다.</p></c:when>
            <c:otherwise>
                <div class="shop-table-scroll" role="region" aria-labelledby="sale-items-title" tabindex="0">
                    <table class="shop-table">
                        <thead><tr><th scope="col">품목 번호</th><th scope="col">상품 번호</th><th scope="col">상품 설명</th><th scope="col" class="shop-money">가격</th><th scope="col">구매</th></tr></thead>
                        <tbody>
                            <c:forEach var="item" items="${itemList}">
                                <c:url var="itemUrl" value="/catalog/viewItem"><c:param name="itemId" value="${item.itemId}" /></c:url>
                                <tr>
                                    <td><a href="<c:out value='${itemUrl}'/>"><c:out value="${item.itemId}" /></a></td>
                                    <td><c:out value="${item.product.productId}" /></td>
                                    <td><c:out value="${item.attribute1}" /> <c:out value="${item.attribute2}" /> <c:out value="${item.attribute3}" /> <c:out value="${item.attribute4}" /> <c:out value="${item.attribute5}" /> <c:out value="${product.name}" /></td>
                                    <td class="shop-money">$<fmt:formatNumber value="${item.listPrice}" pattern="#,##0.00" /></td>
                                    <td><c:url var="addUrl" value="/cart/addItem"><c:param name="workingItemId" value="${item.itemId}" /></c:url>
                <a class="Button" href="<c:out value='${addUrl}'/>">장바구니 담기</a></td>
                                </tr>
                            </c:forEach>
                        </tbody>
                    </table>
                </div>
            </c:otherwise>
        </c:choose>
    </section>
</div>
<%@ include file="../common/IncludeBottom.jsp"%>
