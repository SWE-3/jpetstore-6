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
<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c" %>
<%@ include file="../common/IncludeTop.jsp" %>

<main class="supplies-page" aria-labelledby="supplies-title">
    <h1 id="supplies-title">반려동물 용품</h1>
    <p>새로운 가족과 함께할 일상을 준비해 보세요.</p>
    <p class="supply-meta">용품 종류별 참고 사진은 실제 판매 상품의 규격·구성과 다를 수 있습니다.
        <a href="<c:url value='/images/supply-photo-credits.html'/>">참고 사진 출처·이용 조건</a></p>

    <c:url var="suppliesUrl" value="/catalog/supplies" />
    <form class="supply-search" method="get" action="${suppliesUrl}" role="search" aria-label="반려동물 용품 검색">
        <input type="hidden" name="category" value="<c:out value='${selectedCategory}'/>" />
        <input type="search" name="q" maxlength="100" aria-label="용품 이름"
               value="<c:out value='${search}'/>" placeholder="필요한 반려동물 용품을 검색해 보세요." />
        <button type="submit">검색</button>
    </form>

    <nav class="supply-filters" aria-label="동물별 용품">
        <c:url var="allUrl" value="/catalog/supplies"><c:param name="q" value="${search}" /></c:url>
        <a href="<c:out value='${allUrl}'/>" aria-current="${empty selectedCategory ? 'true' : 'false'}">전체</a>
        <c:forEach var="category" items="${animalCategories}">
            <c:url var="categoryUrl" value="/catalog/supplies">
                <c:param name="category" value="${category.key}" />
                <c:param name="q" value="${search}" />
            </c:url>
            <a href="<c:out value='${categoryUrl}'/>" aria-current="${selectedCategory eq category.key ? 'true' : 'false'}"><c:out value="${category.value}" /></a>
        </c:forEach>
    </nav>

    <c:if test="${not empty cartFeedback}">
        <p class="messages" role="status">
            <c:out value="${cartFeedback}" />
            <c:if test="${cartAdded}"><a href="<c:url value='/cart'/>">장바구니 보기</a></c:if>
        </p>
    </c:if>

    <c:choose>
        <c:when test="${not empty catalogError}">
            <p class="messages" role="alert"><c:out value="${catalogError}" /></p>
        </c:when>
        <c:when test="${empty listings}">
            <p class="supply-empty">${empty search and empty selectedCategory
                ? '현재 등록된 판매 용품이 없습니다.' : '조건에 맞는 용품이 없습니다.'}</p>
        </c:when>
        <c:otherwise>
            <div class="supply-grid">
                <c:forEach var="listing" items="${listings}" varStatus="loop">
                    <article class="supply-card">
                        <div class="supply-image">
                            <c:choose>
                                <c:when test="${not empty listing.image}">
                                    <c:url var="imageUrl" value="${listing.image}" />
                                    <img src="<c:out value='${imageUrl}'/>" alt="" loading="lazy" />
                                </c:when>
                                <c:otherwise><span>이미지 준비 중</span></c:otherwise>
                            </c:choose>
                        </div>
                        <div class="supply-card-body">
                            <c:if test="${not empty listing.imageNote}"><p class="supply-meta"><c:out value="${listing.imageNote}" /></p></c:if>
                            <p class="supply-meta"><c:if test="${not empty supplyCategories[listing.category]}"><c:out value="${supplyCategories[listing.category]}" /> · </c:if>
                                <c:forEach var="animal" items="${listing.animalCategories}" varStatus="tag">
                                    <c:out value="${animalCategories[animal]}" />${tag.last ? '' : ', '}
                                </c:forEach>
                            </p>
                            <h2 id="supply-name-${loop.index}"><c:out value="${listing.name}" /></h2>
                            <c:if test="${listing.demo}"><p class="supply-meta">시연용 상품 · 실제 판매 아님</p></c:if>
                            <c:if test="${not empty listing.description}">
                                <p><c:out value="${listing.description}" /></p>
                            </c:if>
                            <c:if test="${not empty listing.specifications}">
                                <p class="supply-meta"><c:forEach var="specification" items="${listing.specifications}" varStatus="spec">
                                    <c:out value="${specification}" />${spec.last ? '' : ' / '}
                                </c:forEach></p>
                            </c:if>
                            <div class="supply-purchase">
                                <c:if test="${listing.price ne null}">
                                    <strong class="supply-price">$<fmt:formatNumber value="${listing.price}" pattern="#,##0.00" /></strong>
                                </c:if>
                                <p class="supply-meta">
                                    <c:choose>
                                        <c:when test="${listing.purchasable}">구매 가능 · 재고 <c:out value="${listing.stock}" />개</c:when>
                                        <c:when test="${empty listing.itemId}">판매 준비 중</c:when>
                                        <c:when test="${listing.failure eq 'INVALID_PRICE'}">가격 확인 중</c:when>
                                        <c:when test="${listing.failure eq 'OUT_OF_STOCK'}">품절</c:when>
                                        <c:otherwise>현재 판매할 수 없는 상품</c:otherwise>
                                    </c:choose>
                                </p>
                                <c:choose>
                                    <c:when test="${listing.purchasable}">
                                        <form method="post" action="<c:url value='/catalog/supplies/add'/>"
                                              class="supply-add" aria-labelledby="supply-name-${loop.index}">
                                            <input type="hidden" name="offerToken" value="<c:out value='${offerToken}'/>" />
                                            <input type="hidden" name="itemId" value="<c:out value='${listing.itemId}'/>" />
                                            <label for="quantity-${loop.index}">수량</label>
                                            <div class="supply-quantity">
                                                <button type="button" class="button-secondary" data-quantity-step="-1" aria-label="수량 줄이기" hidden>−</button>
                                                <input id="quantity-${loop.index}" type="number" name="quantity"
                                                       value="1" min="1" max="<c:out value='${listing.stock}'/>" step="1" required />
                                                <button type="button" class="button-secondary" data-quantity-step="1" aria-label="수량 늘리기" hidden>+</button>
                                            </div>
                                            <button type="submit">장바구니 담기</button>
                                        </form>
                                    </c:when>
                                    <c:otherwise><button type="button" disabled>장바구니 담기</button></c:otherwise>
                                </c:choose>
                            </div>
                        </div>
                    </article>
                </c:forEach>
            </div>
        </c:otherwise>
    </c:choose>
</main>

<script src="<c:url value='/js/supply-quantity.js'/>" defer></script>
<%@ include file="../common/IncludeBottom.jsp" %>
