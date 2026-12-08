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
    <header class="shop-heading"><h1>배송지 입력</h1><p>상품을 받을 주소를 확인하세요.</p></header>
    <ol class="order-progress" aria-label="주문 단계">
        <li class="step-done">장바구니</li>
        <li aria-current="step">주문 정보</li>
        <li>주문 확인</li>
        <li>주문 완료</li>
    </ol>
    <div class="order-layout">
    <form class="registration-form" method="post" action="${pageContext.request.contextPath}/order/new">
        <input type="hidden" name="confirmed" value="false" />

<fieldset><legend>배송지</legend><div class="account-fields">
        <div class="account-field"><label for="order-shipToFirstName">이름</label><input id="order-shipToFirstName" type="text" name="shipToFirstName" value="<c:out value=\'${order.shipToFirstName}\'/>" /></div>
        <div class="account-field"><label for="order-shipToLastName">성</label><input id="order-shipToLastName" type="text" name="shipToLastName" value="<c:out value=\'${order.shipToLastName}\'/>" /></div>
        <div class="account-field form-wide"><label for="order-shipAddress1">기본 주소</label><input id="order-shipAddress1" type="text" name="shipAddress1" value="<c:out value=\'${order.shipAddress1}\'/>" /></div>
        <div class="account-field form-wide"><label for="order-shipAddress2">상세 주소</label><input id="order-shipAddress2" type="text" name="shipAddress2" value="<c:out value=\'${order.shipAddress2}\'/>" /></div>
        <div class="account-field"><label for="order-shipCity">도시</label><input id="order-shipCity" type="text" name="shipCity" value="<c:out value=\'${order.shipCity}\'/>" /></div>
        <div class="account-field"><label for="order-shipState">주·도</label><input id="order-shipState" type="text" name="shipState" value="<c:out value=\'${order.shipState}\'/>" /></div>
        <div class="account-field"><label for="order-shipZip">우편번호</label><input id="order-shipZip" type="text" name="shipZip" value="<c:out value=\'${order.shipZip}\'/>" /></div>
        <div class="account-field"><label for="order-shipCountry">국가</label><input id="order-shipCountry" type="text" name="shipCountry" value="<c:out value=\'${order.shipCountry}\'/>" /></div>
        </div></fieldset>

        <button type="submit" name="newOrder" value="Continue">주문 확인으로</button>

    </form>
    <c:if test="${not empty order.totalPrice}">
        <aside class="order-summary">
            <h2>주문 요약</h2>
            <dl><dt>상품 합계</dt><dd>$<fmt:formatNumber value="${order.totalPrice}" pattern="#,##0.00"/></dd></dl>
        </aside>
    </c:if>
    </div>
</div>

<%@ include file="../common/IncludeBottom.jsp"%>
