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



<section class="shop-page final-page order-page" lang="ko"><header class="shop-heading"><h1>주문 내역</h1></header><c:if test="${empty orderList}"><p>주문 내역이 없습니다.</p></c:if><c:if test="${not empty orderList}"><div class="shop-table-scroll" tabindex="0" role="region" aria-label="주문 정보"><table class="shop-table">
    <tr>
        <th>주문 번호</th>
        <th>주문 일자</th>
        <th>주문 금액</th>
    </tr>

    <c:forEach var="order" items="${orderList}">
        <tr>
            <td><a href="${pageContext.request.contextPath}/order/view?orderId=${order.orderId}">${order.orderId}</a></td>
            <td>${order.formattedOrderDate}</td>
            <td>$<fmt:formatNumber value="${order.totalPrice}" pattern="#,##0.00" /></td>
        </tr>
    </c:forEach>
</table></div></c:if></section>

<%@ include file="../common/IncludeBottom.jsp"%>
