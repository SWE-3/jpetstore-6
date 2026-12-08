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

<div id="BackLink"><a href="${pageContext.request.contextPath}/catalog">메인으로 돌아가기</a></div>

    <div id="Catalog" class="shop-page final-page order-page" lang="ko">
    <header class="shop-heading"><h1>주문 확인</h1></header>
    <ol class="order-progress" aria-label="주문 단계">
        <li class="step-done">장바구니</li>
        <li class="step-done">주문 정보</li>
        <li aria-current="step">주문 확인</li>
        <li>주문 완료</li>
    </ol>
    <p>아래 주문 정보를 확인한 뒤 주문을 확정하세요.</p>

        <%@ include file="IncludeOrderItems.jspf" %>

        <%@ include file="IncludeOrderAddresses.jspf" %>

        <form method="post" action="${pageContext.request.contextPath}/order/new">
            <input type="hidden" name="confirmed" value="true" />
            <button type="submit" class="Button">주문 확정</button>
        </form>
    </div>

<%@ include file="../common/IncludeBottom.jsp"%>
