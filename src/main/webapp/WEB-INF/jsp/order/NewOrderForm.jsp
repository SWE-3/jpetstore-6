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
    <header class="shop-heading"><h1>주문 정보</h1><p>결제 정보와 청구지를 확인하고 주문을 진행하세요.</p></header>
    <ol class="order-progress" aria-label="주문 단계">
        <li class="step-done">장바구니</li>
        <li aria-current="step">주문 정보</li>
        <li>주문 확인</li>
        <li>주문 완료</li>
    </ol>
    <div class="order-layout">
    <form class="registration-form" method="post" action="${pageContext.request.contextPath}/order/new">

        <fieldset>
            <legend>결제 정보</legend>
            <p class="order-demo" id="order-demo">이 화면에서는 실제 결제가 이루어지지 않습니다. 시연용 카드 정보를 사용해 주세요.</p>
            <div class="account-fields">
        <div class="account-field"><label for="order-cardType">카드 종류</label><select id="order-cardType" name="cardType">
                        <c:forEach var="type" items="${creditCardTypes}">
                            <option value="<c:out value=\'${type}\'/>"><c:out value="${type}"/></option>
                    </c:forEach>
                    </select></div>
        <div class="account-field form-wide"><label for="order-creditCard">카드 번호</label><input id="order-creditCard" type="text" name="creditCard" aria-describedby="order-demo" value="<c:out value=\'${order.creditCard}\'/>" /></div>
        <div class="account-field"><label for="order-expiryDate">유효 기간 (월/연도)</label><input id="order-expiryDate" type="text" name="expiryDate" value="<c:out value=\'${order.expiryDate}\'/>" /></div>
        </div></fieldset>
        <fieldset><legend>청구지</legend><div class="account-fields">
        <div class="account-field"><label for="order-billToFirstName">이름</label><input id="order-billToFirstName" type="text" name="billToFirstName" value="<c:out value=\'${order.billToFirstName}\'/>" /></div>
        <div class="account-field"><label for="order-billToLastName">성</label><input id="order-billToLastName" type="text" name="billToLastName" value="<c:out value=\'${order.billToLastName}\'/>" /></div>
        <div class="account-field form-wide"><label for="order-billAddress1">기본 주소</label><input id="order-billAddress1" type="text" name="billAddress1" value="<c:out value=\'${order.billAddress1}\'/>" /></div>
        <div class="account-field form-wide"><label for="order-billAddress2">상세 주소</label><input id="order-billAddress2" type="text" name="billAddress2" value="<c:out value=\'${order.billAddress2}\'/>" /></div>
        <div class="account-field"><label for="order-billCity">도시</label><input id="order-billCity" type="text" name="billCity" value="<c:out value=\'${order.billCity}\'/>" /></div>
        <div class="account-field"><label for="order-billState">주·도</label><input id="order-billState" type="text" name="billState" value="<c:out value=\'${order.billState}\'/>" /></div>
        <div class="account-field"><label for="order-billZip">우편번호</label><input id="order-billZip" type="text" name="billZip" value="<c:out value=\'${order.billZip}\'/>" /></div>
        <div class="account-field"><label for="order-billCountry">국가</label><input id="order-billCountry" type="text" name="billCountry" value="<c:out value=\'${order.billCountry}\'/>" /></div>
        <label class="account-option"><input type="checkbox" name="shippingAddressRequired" value="true" /> 다른 배송지 사용</label>
        </div></fieldset>

        <button type="submit" name="newOrder" value="Continue">다음 단계로</button>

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
