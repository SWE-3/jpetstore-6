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

<section id="Catalog" class="shop-page final-page order-page" lang="ko"><header class="shop-heading"><h1>장바구니 상품 확인</h1></header>
    <ol class="order-progress" aria-label="주문 단계">
        <li aria-current="step">장바구니</li>
        <li>주문 정보</li>
        <li>주문 확인</li>
        <li>주문 완료</li>
    </ol>
    <p><a href="../cart">장바구니로 돌아가기</a></p>                <div class="shop-table-scroll" tabindex="0" role="region" aria-label="주문 정보"><table class="shop-table">

                    <tr>
                        <td><b>품목 번호</b></td>
                        <td><b>상품 번호</b></td>
                        <td><b>상품 설명</b></td>
                        <td><b>재고 상태</b></td>
                        <td><b>수량</b></td>
                        <td><b>단가</b></td>
                        <td><b>상품 합계</b></td>
                    </tr>

                    <c:forEach var="cartItem" items="${cart.cartItemList}">
                        <tr>
                            <td><a href="${pageContext.request.contextPath}/catalog/viewItem?itemId=${cartItem.item.itemId}">${cartItem.item.itemId}</a></td>
                            <td>${cartItem.item.product.productId}</td>
                            <td>${cartItem.item.attribute1} ${cartItem.item.attribute2} ${cartItem.item.attribute3} ${cartItem.item.attribute4}
                                ${cartItem.item.attribute5} ${cartItem.item.product.name}</td>
                            <td>${cartItem.inStock}</td>
                            <td>${cartItem.quantity}</td>
                            <td><fmt:formatNumber value="${cartItem.item.listPrice}" pattern="$#,##0.00" /></td>
                            <td><fmt:formatNumber value="${cartItem.total}" pattern="$#,##0.00" /></td>
                        </tr>
                    </c:forEach>
                    <tr>
                        <td colspan="7">상품 합계: <fmt:formatNumber value="${cart.subTotal}" pattern="$#,##0.00" /></td>
                    </tr>
                </table></div></section>

<%@ include file="../common/IncludeBottom.jsp"%>
