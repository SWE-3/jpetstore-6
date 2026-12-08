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
<%@ include file="IncludeAnimalCategories.jspf"%>
<c:set var="categoryLabel" value="${animalCategories[category.categoryId]}" />
<div id="Catalog" class="shop-page" lang="ko">
    <nav class="shop-path" aria-label="현재 위치">
        <a href="${pageContext.request.contextPath}/catalog">홈</a>
        <a href="${pageContext.request.contextPath}/catalog#animal-categories">동물 살펴보기</a>
        <span aria-current="page"><c:out value="${empty categoryLabel ? category.name : categoryLabel}" /></span>
    </nav>
    <header class="shop-heading">
        <h1><c:out value="${empty categoryLabel ? category.name : categoryLabel}" /> 둘러보기</h1>
        <p>다양한 종류를 살펴보고 관심 있는 동물을 선택해 보세요.</p>
    </header>
    <nav class="shop-categories" aria-label="동물 카테고리">
        <c:forEach var="animalCategory" items="${animalCategories}">
            <c:url var="categoryUrl" value="/catalog/viewCategory"><c:param name="categoryId" value="${animalCategory.key}" /></c:url>
            <a href="<c:out value='${categoryUrl}'/>" <c:if test="${category.categoryId == animalCategory.key}">aria-current="page"</c:if>><c:out value="${animalCategory.value}" /></a>
        </c:forEach>
    </nav>
    <c:if test="${empty productList}"><p class="shop-empty">등록된 동물이 없습니다.</p></c:if>
    <ul class="breed-grid">
        <c:forEach var="product" items="${productList}">
            <%@ include file="IncludeBreedPresentation.jspf"%>
            <c:url var="productUrl" value="/catalog/viewProduct"><c:param name="productId" value="${product.productId}" /></c:url>
            <li>
                <a class="breed-card" href="<c:out value='${productUrl}'/>" data-product-id="<c:out value='${product.productId}'/>">
                    <%@ include file="IncludeBreedImage.jspf"%>
                    <div class="breed-card-copy">
                        <h2><c:out value="${breedLabel}" /></h2>
                        <c:if test="${not empty breedNames[product.productId]}"><span lang="en"><c:out value="${product.name}" /></span></c:if>
                        <small><c:out value="${product.productId}" /></small>
                    </div>
                </a>
            </li>
        </c:forEach>
    </ul>
    <p class="shop-image-note">이미지는 동물 종류를 소개하기 위한 대표 사진입니다. <a href="<c:url value='/images/animal-photo-credits.html'/>">사진 출처·종 구분 안내</a></p>
</div>
<%@ include file="../common/IncludeBottom.jsp"%>
