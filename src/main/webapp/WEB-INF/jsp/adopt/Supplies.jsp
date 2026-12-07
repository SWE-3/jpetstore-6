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
<%@ taglib uri="http://java.sun.com/jsp/jstl/functions" prefix="fn"%>
<%@ include file="../common/IncludeTop.jsp"%>

<main id="Catalog" class="adopt-content" lang="ko">
    <h1>필수 준비물 및 예상 비용</h1>
    <p>선택한 동물 · <c:out value="${animalName}"/></p>
    <p><a href="<c:url value='/adopt/photo'/>">집 사진 단계로 돌아가기</a></p>

    <c:if test="${not empty supplyError}">
        <p class="adopt-error" role="alert"><c:out value="${supplyError}"/></p>
    </c:if>

    <c:choose>
        <c:when test="${empty estimate}">
            <p>선택한 동물의 승인된 필수 준비물 목록을 확인할 수 없어 예상 비용을 산정할 수 없습니다.</p>
        </c:when>
        <c:otherwise>
            <p id="supplyQuantityHelp">미보유 준비물은 기본 1개와 추가 구매 개수로 계산합니다. 개수는 비용 계산용이며 사육 권장 수량과 별개입니다. 보유 항목은 비용에서 제외됩니다. 입력을 바꾼 뒤 다시 계산하면 예상 비용이 갱신됩니다.</p>
            <c:url var="suppliesUrl" value="/adopt/supplies"/>
            <form id="supplyEstimateForm" action="${suppliesUrl}" method="post">
                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                <input type="hidden" name="revision" value="<c:out value='${revision}'/>">
                <c:forEach var="line" items="${estimate.lines}" varStatus="row">
                    <c:set var="demoItem" value="${fn:startsWith(line.itemId, 'DMI-')}"/>
                    <fieldset>
                        <legend><c:out value="${line.supplyName}"/></legend>
                        <p>규격 · <c:out value="${empty line.specification ? '확인되지 않음' : line.specification}"/></p>
                        <p>연결 상품 ·
                            <c:choose>
                                <c:when test="${demoItem}">시연용 가상 상품 (<c:out value="${line.itemId}"/>)</c:when>
                                <c:when test="${not empty line.itemId}"><c:out value="${line.itemId}"/></c:when>
                                <c:otherwise>확인된 상품 없음</c:otherwise>
                            </c:choose>
                        </p>
                        <c:if test="${demoItem}">
                            <p>규격·가격·재고는 시연용 임시 데이터입니다. 실제 판매 및 사육 권장 정보와 별개입니다.</p>
                        </c:if>
                        <p>상품 단가 ·
                            <c:choose>
                                <c:when test="${line.unitPrice ne null}">$<fmt:formatNumber value="${line.unitPrice}" pattern="#,##0.00"/></c:when>
                                <c:otherwise>미산정</c:otherwise>
                            </c:choose>
                        </p>
                        <p>재고 ·
                            <c:choose>
                                <c:when test="${line.stockState eq 'AVAILABLE'}">수량 충족</c:when>
                                <c:when test="${line.stockState eq 'INSUFFICIENT'}">수량 부족</c:when>
                                <c:when test="${line.stockState eq 'OUT_OF_STOCK'}">품절</c:when>
                                <c:otherwise>미확인</c:otherwise>
                            </c:choose>
                            / 판매 상태 ·
                            <c:choose>
                                <c:when test="${demoItem}">시연 전용</c:when>
                                <c:when test="${saleStatuses[line.supplyId] eq 'SELLABLE'}">판매 가능</c:when>
                                <c:when test="${saleStatuses[line.supplyId] eq 'NOT_FOR_SALE'}">판매 불가</c:when>
                                <c:otherwise>미확인</c:otherwise>
                            </c:choose>
                        </p>
                        <label>
                            <input type="checkbox" name="ownedIds" value="<c:out value='${line.supplyId}'/>"
                                ${line.owned ? 'checked' : ''}> 이미 보유함
                        </label>
                        <label for="supplyQuantity${row.index}">추가 구매 개수</label>
                        <input id="supplyQuantity${row.index}" name="additionalQuantity.<c:out value='${line.supplyId}'/>"
                            type="number" inputmode="numeric" min="0" max="2147483646" step="1" required
                            aria-describedby="supplyQuantityHelp" value="<c:out value='${additionalQuantities[line.supplyId] ne null ? additionalQuantities[line.supplyId] : 0}'/>">
                        <p>예상 비용 ·
                            <c:choose>
                                <c:when test="${line.owned}">보유로 제외</c:when>
                                <c:when test="${line.estimatedAmount ne null}">$<fmt:formatNumber value="${line.estimatedAmount}" pattern="#,##0.00"/> (<c:out value="${line.purchaseQuantity}"/>개)</c:when>
                                <c:when test="${line.mappingState ne 'VERIFIED'}">미산정 (상품 매핑 미확인)</c:when>
                                <c:when test="${line.costState eq 'DUPLICATE_ITEM'}">미산정 (연결 상품 중복)</c:when>
                                <c:otherwise>미산정 (단가 미확인)</c:otherwise>
                            </c:choose>
                        </p>
                    </fieldset>
                </c:forEach>
                <button type="submit">예상 비용 다시 계산</button>
            </form>
            <section aria-labelledby="supplyTotal">
                <h2 id="supplyTotal">전체 예상 비용</h2>
                <c:choose>
                    <c:when test="${estimate.completeTotal ne null}">
                        <p>총액 · <strong>$<fmt:formatNumber value="${estimate.completeTotal}" pattern="#,##0.00"/></strong></p>
                    </c:when>
                    <c:otherwise>
                        <p>총액 미산정 · <c:out value="${fn:length(estimate.unpricedSupplyIds)}"/>개 항목의 비용을 확인할 수 없습니다.</p>
                        <c:if test="${estimate.calculatedRequiredSubtotal ne null}">
                            <p>확인된 금액의 부분 합계 · <strong>$<fmt:formatNumber value="${estimate.calculatedRequiredSubtotal}" pattern="#,##0.00"/></strong></p>
                        </c:if>
                    </c:otherwise>
                </c:choose>
            </section>
            <script defer src="<c:url value='/js/adopt-supplies.js'/>"></script>
        </c:otherwise>
    </c:choose>
</main>

<%@ include file="../common/IncludeBottom.jsp"%>
