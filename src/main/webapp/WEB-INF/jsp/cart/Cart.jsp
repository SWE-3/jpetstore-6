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
<div id="Catalog" class="shop-page" lang="ko">
    <nav class="shop-path" aria-label="현재 위치"><a href="${pageContext.request.contextPath}/catalog">홈</a><span aria-current="page">장바구니</span></nav>
    <div id="Cart">
        <header class="shop-heading">
            <h1>장바구니</h1>
            <p>담은 상품과 수량을 확인해 주세요.</p>
        </header>
        <c:if test="${not empty supplyCartNotice}">
            <p class="shop-notice" role="status"><c:out value="${supplyCartNotice}"/></p>
        </c:if>
        <c:choose>
            <c:when test="${cart.numberOfItems == 0}">
                <section class="shop-empty" aria-labelledby="empty-cart-title">
                    <img src="${pageContext.request.contextPath}/images/cart-jpetaidopt.svg" alt="" width="44" height="44" />
                    <h2 id="empty-cart-title">장바구니가 비어 있습니다.</h2>
                    <p>반려동물과 함께할 일상에 필요한 용품을 둘러보세요.</p>
                    <div class="shop-actions">
                        <a class="Button" href="${pageContext.request.contextPath}/catalog/supplies">동물 용품 둘러보기</a>
                        <a class="Button Button--secondary" href="${pageContext.request.contextPath}/catalog">메인으로 돌아가기</a>
                    </div>
                </section>
            </c:when>
            <c:otherwise>
                <div class="cart-layout">
                    <form method="post" action="${pageContext.request.contextPath}/cart/update" id="cart-update">
                        <ul class="cart-lines" aria-label="담은 상품">
                            <c:forEach var="cartItem" items="${cart.cartItemList}" varStatus="line">
                                <c:url var="cartItemUrl" value="/catalog/viewItem"><c:param name="itemId" value="${cartItem.item.itemId}" /></c:url>
                                <c:url var="removeItemUrl" value="/cart/removeItem"><c:param name="workingItemId" value="${cartItem.item.itemId}" /></c:url>
                                <li class="cart-line" data-item-id="<c:out value='${cartItem.item.itemId}'/>">
                                    <div class="cart-line-product">
                                        <span class="cart-line-icon"><img src="${pageContext.request.contextPath}/images/cart-jpetaidopt.svg" alt="" width="44" height="44" /></span>
                                        <div>
                                            <h2><a href="<c:out value='${cartItemUrl}'/>"><c:out value="${cartItem.item.product.name}" /></a></h2>
                                            <p><c:out value="${cartItem.item.attribute1}" /> <c:out value="${cartItem.item.attribute2}" /> <c:out value="${cartItem.item.attribute3}" /> <c:out value="${cartItem.item.attribute4}" /> <c:out value="${cartItem.item.attribute5}" /></p>
                                            <small>상품 <c:out value="${cartItem.item.product.productId}" /> · 품목 <c:out value="${cartItem.item.itemId}" /></small>
                                            <span class="shop-stock ${cartItem.inStock ? 'is-available' : 'is-unavailable'}">${cartItem.inStock ? '재고 있음' : '재고 부족'}</span>
                                        </div>
                                    </div>
                                    <dl class="cart-amounts">
                                        <div><dt>단가</dt><dd class="shop-money">$<fmt:formatNumber value="${cartItem.item.listPrice}" pattern="#,##0.00" /></dd></div>
                                        <div><dt><label for="cart-quantity-${line.index}">수량</label></dt><dd><input id="cart-quantity-${line.index}" type="text" inputmode="numeric" name="<c:out value='${cartItem.item.itemId}'/>" value="${cartItem.quantity}" /></dd></div>
                                        <div><dt>상품 합계</dt><dd class="shop-money">$<fmt:formatNumber value="${cartItem.total}" pattern="#,##0.00" /></dd></div>
                                    </dl>
                                    <a class="cart-remove" href="<c:out value='${removeItemUrl}'/>" aria-label="<c:out value='${cartItem.item.itemId}'/> 장바구니에서 삭제">삭제</a>
                                </li>
                            </c:forEach>
                        </ul>
                        <div class="shop-actions">
                            <button class="Button Button--secondary" type="submit" name="updateCartQuantities" value="Update Cart">수량 변경 반영</button>
                            <a href="${pageContext.request.contextPath}/catalog">메인으로 돌아가기</a>
                        </div>
                    </form>
                    <aside class="cart-summary" aria-labelledby="cart-summary-title">
                        <h2 id="cart-summary-title">주문 요약</h2>
                        <dl><div><dt>전체 상품 합계</dt><dd id="cart-subtotal" class="shop-money">$<fmt:formatNumber value="${cart.subTotal}" pattern="#,##0.00" /></dd></div></dl>
                        <a class="Button" href="${pageContext.request.contextPath}/order/new">주문하기</a>
                    </aside>
                </div>
            </c:otherwise>
        </c:choose>
    </div>
    <div id="MyList">
        <c:if test="${sessionScope.accountBean != null && sessionScope.accountBean.authenticated && sessionScope.accountBean.account.listOption}">
            <%@ include file="IncludeMyList.jsp"%>
        </c:if>
    </div>
</div>
<%@ include file="../common/IncludeBottom.jsp"%>
