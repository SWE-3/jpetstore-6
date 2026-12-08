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

    <div id="Catalog" class="shop-page final-page" lang="ko">
    <header class="shop-heading"><h1>주문 확인</h1></header>
    <ol class="order-progress" aria-label="주문 단계"><li>주문 정보</li><li aria-current="step">주문 확인</li><li>주문 완료</li></ol>
    <p>아래 주문 정보를 확인한 뒤 주문을 확정하세요.</p>

        <div class="shop-table-scroll" tabindex="0" role="region" aria-label="주문 정보"><table class="shop-table">
            <tr>
                <th align="center" colspan="2">
                    주문 정보
                    <br />
                    <font size="3"><b>${order.formattedOrderDate}</b></font>
                </th>
            </tr>

            <tr>
                <th colspan="2">청구지</th>
            </tr>
            <tr>
                <td>이름</td>
                <td><c:out value="${order.billToFirstName}" /></td>
            </tr>
            <tr>
                <td>성</td>
                <td><c:out value="${order.billToLastName}" /></td>
            </tr>
            <tr>
                <td>기본 주소</td>
                <td><c:out value="${order.billAddress1}" /></td>
            </tr>
            <tr>
                <td>상세 주소</td>
                <td><c:out value="${order.billAddress2}" /></td>
            </tr>
            <tr>
                <td>도시</td>
                <td><c:out value="${order.billCity}" /></td>
            </tr>
            <tr>
                <td>주·도</td>
                <td><c:out value="${order.billState}" /></td>
            </tr>
            <tr>
                <td>우편번호</td>
                <td><c:out value="${order.billZip}" /></td>
            </tr>
            <tr>
                <td>국가</td>
                <td><c:out value="${order.billCountry}" /></td>
            </tr>
            <tr>
                <th colspan="2">배송지</th>
            </tr>
            <tr>
                <td>이름</td>
                <td><c:out value="${order.shipToFirstName}" /></td>
            </tr>
            <tr>
                <td>성</td>
                <td><c:out value="${order.shipToLastName}" /></td>
            </tr>
            <tr>
                <td>기본 주소</td>
                <td><c:out value="${order.shipAddress1}" /></td>
            </tr>
            <tr>
                <td>상세 주소</td>
                <td><c:out value="${order.shipAddress2}" /></td>
            </tr>
            <tr>
                <td>도시</td>
                <td><c:out value="${order.shipCity}" /></td>
            </tr>
            <tr>
                <td>주·도</td>
                <td><c:out value="${order.shipState}" /></td>
            </tr>
            <tr>
                <td>우편번호</td>
                <td><c:out value="${order.shipZip}" /></td>
            </tr>
            <tr>
                <td>국가</td>
                <td><c:out value="${order.shipCountry}" /></td>
            </tr>

        </table></div>

        <%@ include file="IncludeOrderItems.jspf" %>

        <form method="post" action="${pageContext.request.contextPath}/order/new">
            <input type="hidden" name="confirmed" value="true" />
            <button type="submit" class="Button">주문 확정</button>
        </form>
    </div>

<%@ include file="../common/IncludeBottom.jsp"%>
