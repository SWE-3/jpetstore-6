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

<div id="Catalog" class="shop-page final-page order-page" lang="ko">
    <c:set var="orderCompleted" value="${message eq 'Thank you, your order has been submitted.'}"/>
    <header class="shop-heading"><h1><c:choose><c:when test="${orderCompleted}">주문 완료</c:when><c:otherwise>주문 상세</c:otherwise></c:choose></h1></header>
    <nav class="shop-actions" aria-label="주문 메뉴"><a href="./list">주문 내역</a><a href="${pageContext.request.contextPath}/catalog">쇼핑 계속하기</a></nav>

    <c:if test="${orderCompleted}">
        <ol class="order-progress" aria-label="주문 단계">
        <li class="step-done">장바구니</li>
        <li class="step-done">주문 정보</li>
        <li class="step-done">주문 확인</li>
        <li aria-current="step">주문 완료</li>
    </ol>
        <p class="order-success" role="status">주문이 정상적으로 접수되었습니다.</p>
    </c:if>
    <p><strong>주문 번호 <c:out value="${order.orderId}"/></strong> · <c:out value="${order.formattedOrderDate}"/></p>
    <%@ include file="IncludeOrderItems.jspf" %>
    <%@ include file="IncludeOrderAddresses.jspf" %>
    <section class="order-address order-details">
        <h2>결제 및 배송 정보</h2>
        <dl>
            <dt>카드 종류</dt><dd><c:out value="${order.cardType}"/></dd>
            <dt>카드 번호</dt><dd>••••</dd>
            <dt>유효 기간</dt><dd><c:out value="${order.expiryDate}"/></dd>
            <dt>배송 업체</dt><dd><c:out value="${order.courier}"/></dd>
            <dt>상태</dt><dd><c:out value="${order.status}"/></dd>
        </dl>
    </section>

</div>

<%@ include file="../common/IncludeBottom.jsp"%>
