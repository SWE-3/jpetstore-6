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

<div id="Catalog" class="shop-page final-page" lang="ko">
    <header class="shop-heading"><h1>주문 정보</h1><p>결제 화면에서는 예시 카드 정보를 사용하세요.</p></header>
    <ol class="order-progress" aria-label="주문 단계"><li aria-current="step">주문 정보</li><li>주문 확인</li><li>주문 완료</li></ol>
    <form class="registration-form" method="post" action="${pageContext.request.contextPath}/order/new">

<fieldset><legend>결제 정보</legend><div class="account-fields">
        <div class="account-field"><label for="order-cardType">카드 종류</label><select id="order-cardType" name="cardType">
                        <c:forEach var="type" items="${creditCardTypes}">
                            <option value="${type}">${type}</option>
                    </c:forEach>
                    </select></div>
        <div class="account-field"><label for="order-creditCard">카드 번호</label><input id="order-creditCard" type="text" name="creditCard" value="${order.creditCard}" /></div>
        <div class="account-field"><label for="order-expiryDate">유효 기간 (MM/YYYY)</label><input id="order-expiryDate" type="text" name="expiryDate" value="${order.expiryDate}" /></div>
        </div></fieldset>
        <fieldset><legend>청구지</legend><div class="account-fields">
        <div class="account-field"><label for="order-billToFirstName">이름</label><input id="order-billToFirstName" type="text" name="billToFirstName" value="${order.billToFirstName}" /></div>
        <div class="account-field"><label for="order-billToLastName">성</label><input id="order-billToLastName" type="text" name="billToLastName" value="${order.billToLastName}" /></div>
        <div class="account-field"><label for="order-billAddress1">기본 주소</label><input id="order-billAddress1" type="text" size="40" name="billAddress1" value="${order.billAddress1}" /></div>
        <div class="account-field"><label for="order-billAddress2">상세 주소</label><input id="order-billAddress2" type="text" size="40" name="billAddress2" value="${order.billAddress2}" /></div>
        <div class="account-field"><label for="order-billCity">도시</label><input id="order-billCity" type="text" name="billCity" value="${order.billCity}" /></div>
        <div class="account-field"><label for="order-billState">주·도</label><input id="order-billState" type="text" size="4" name="billState" value="${order.billState}" /></div>
        <div class="account-field"><label for="order-billZip">우편번호</label><input id="order-billZip" type="text" size="10" name="billZip" value="${order.billZip}" /></div>
        <div class="account-field"><label for="order-billCountry">국가</label><input id="order-billCountry" type="text" size="15" name="billCountry" value="${order.billCountry}" /></div>
        <label class="account-option"><input type="checkbox" name="shippingAddressRequired" value="true" /> 다른 배송지 사용</label>
        </div></fieldset>

        <button type="submit" name="newOrder" value="Continue">계속</button>

    </form>
</div>

<%@ include file="../common/IncludeBottom.jsp"%>
