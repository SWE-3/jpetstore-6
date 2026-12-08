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
    <header class="shop-heading"><h1><c:choose><c:when test="${message eq 'Thank you, your order has been submitted.'}">주문 완료</c:when><c:otherwise>주문 상세</c:otherwise></c:choose></h1></header>
    <nav class="shop-actions" aria-label="주문 메뉴"><a href="./list">주문 내역</a></nav>

    <div class="shop-table-scroll" tabindex="0" role="region" aria-label="주문 정보"><table class="shop-table">
        <tr>
            <th align="center" colspan="2">주문 번호 ${order.orderId} ${order.formattedOrderDate}</th>
        </tr>
        <tr>
            <th colspan="2">결제 정보</th>
        </tr>
        <tr>
            <td>카드 종류</td>
            <td><c:out value="${order.cardType}" /></td>
        </tr>
        <tr>
            <td>카드 번호</td>
            <td>••••</td>
        </tr>
        <tr>
            <td>유효 기간 (MM/YYYY)</td>
            <td><c:out value="${order.expiryDate}" /></td>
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
        <tr>
            <td>배송 업체</td>
            <td><c:out value="${order.courier}" /></td>
        </tr>
        <tr>
            <td colspan="2">상태: <c:out value="${order.status}" /></td>
        </tr>
        <tr>
            <td colspan="2">
                <table>
                    <tr>
                        <th>품목 번호</th>
                        <th>상품 설명</th>
                        <th>수량</th>
                        <th>단가</th>
                        <th>상품 합계</th>
                    </tr>
                    <c:forEach var="lineItem" items="${order.lineItems}">
                        <tr>
                            <td><a href="${pageContext.request.contextPath}/catalog/viewItem?itemId=${lineItem.item.itemId}">${lineItem.item.itemId}</a></td>
                            <td><c:if test="${lineItem.item != null}">
                                ${lineItem.item.attribute1}
                                ${lineItem.item.attribute2}
                                ${lineItem.item.attribute3}
                                ${lineItem.item.attribute4}
                                ${lineItem.item.attribute5}
                                ${lineItem.item.product.name}
                                </c:if>
                                <c:if test="${lineItem.item == null}">
                                    <i>상품 설명을 확인할 수 없습니다</i>
                                </c:if>
                            </td>

                            <td>${lineItem.quantity}</td>
                            <td>$<fmt:formatNumber value="${lineItem.unitPrice}" pattern="#,##0.00" /></td>
                            <td>$<fmt:formatNumber value="${lineItem.total}" pattern="#,##0.00" /></td>
                        </tr>
                    </c:forEach>
                    <tr>
                        <th colspan="5">주문 금액: $<fmt:formatNumber value="${order.totalPrice}" pattern="#,##0.00" /></th>
                    </tr>
                </table>
            </td>
        </tr>

    </table></div>

</div>

<%@ include file="../common/IncludeBottom.jsp"%>
