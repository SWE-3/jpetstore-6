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

<main id="Catalog" class="adopt-content final-adopt wide-page" lang="ko">
    <header class="shop-heading"><h1>준비물과 예상 비용</h1><p>품목과 수량을 확인하고 필요한 준비물을 선택하세요.</p></header>
    <%@ include file="../catalog/IncludeBreedNames.jspf"%>
    <p>선택한 동물 · <c:out value="${empty breedNames[animalId] ? animalName : breedNames[animalId]}"/></p>
    <p><a href="<c:url value='/adopt/care-plan'/>">양육 계획으로 돌아가기</a></p>

    <c:if test="${not empty supplyError}">
        <p class="adopt-error" role="alert"><c:out value="${supplyError}"/></p>
    </c:if>
    <c:if test="${not empty cartError}">
        <p class="adopt-error" role="alert">
            <c:out value="${cartError}"/>
            <c:if test="${not empty cartErrorItem}">상품 · <c:out value="${cartErrorItem}"/></c:if>
        </p>
    </c:if>
    <c:url var="supplyCartUrl" value="/adopt/cart/items"/>
    <c:if test="${not empty cartConfirmation}">
        <section aria-labelledby="cartConfirmationTitle">
            <h2 id="cartConfirmationTitle">상품 단가 재확인</h2>
            <form id="supplyPriceConfirmationForm" action="${supplyCartUrl}" method="post">
                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                <input type="hidden" name="revision" value="<c:out value='${revision}'/>">
                <input type="hidden" name="cartRequestId" value="<c:out value='${cartRequestId}'/>">
                <c:forEach var="line" items="${estimate.lines}">
                    <c:if test="${line.owned}">
                        <input type="hidden" name="ownedIds" value="<c:out value='${line.supplyId}'/>">
                    </c:if>
                </c:forEach>
                <c:forEach var="entry" items="${additionalQuantities}">
                    <input type="hidden" name="additionalQuantity.<c:out value='${entry.key}'/>" value="<c:out value='${entry.value}'/>">
                </c:forEach>
                <ul>
                    <c:forEach var="row" items="${cartConfirmation}">
                        <li>
                            <c:if test="${fn:startsWith(row.itemId, 'DMI-')}">시연용 가상 상품 · </c:if>
                            <c:out value="${row.itemId}"/> · <c:out value="${row.quantity}"/>개 ·
                            <c:if test="${row.changed}">
                                이전 단가
                                <c:choose>
                                    <c:when test="${row.priorPrice ne null}"><fmt:formatNumber value="${row.priorPrice}" pattern="#,##0"/>원</c:when>
                                    <c:otherwise>미확인</c:otherwise>
                                </c:choose>
                                → 현재 단가
                            </c:if>
                            <c:choose>
                                <c:when test="${row.price ne null}"><strong><fmt:formatNumber value="${row.price}" pattern="#,##0"/>원</strong></c:when>
                                <c:otherwise>단가 미확인</c:otherwise>
                            </c:choose>
                            <input type="hidden" name="cartSupplyIds" value="<c:out value='${row.supplyId}'/>">
                            <input type="hidden" name="cartItem.<c:out value='${row.supplyId}'/>" value="<c:out value='${row.itemId}'/>">
                            <input type="hidden" name="cartPrice.<c:out value='${row.supplyId}'/>" value="<c:out value='${row.price}'/>">
                        </li>
                    </c:forEach>
                </ul>
                <button type="submit">표시된 단가로 장바구니에 담기</button>
            </form>
            <button type="submit" form="supplyEstimateForm">재확인 취소 및 선택 수정</button>
        </section>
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
                <input type="hidden" name="cartRequestId" value="<c:out value='${cartRequestId}'/>">
                <p class="info-note">상품·규격·가격·재고는 시연용 임시 데이터이며 실제 판매 및 사육 권장 정보와 별개입니다.</p>
                <div class="card-grid card-grid--2">
                <c:forEach var="line" items="${estimate.lines}" varStatus="row">
                    <c:set var="demoItem" value="${fn:startsWith(line.itemId, 'DMI-')}"/>
                    <c:if test="${not empty line.itemId}">
                        <c:url var="itemUrl" value="/catalog/viewItem"><c:param name="itemId" value="${line.itemId}"/></c:url>
                    </c:if>
                    <fieldset>
                        <legend><c:out value="${line.supplyName}"/></legend>
                        <c:set var="options" value="${supplyOptions[line.supplyId]}"/>
                        <c:if test="${fn:length(options) gt 1}">
                            <label for="supplyOption${row.index}">상품 선택</label>
                            <select id="supplyOption${row.index}" name="cartItem.<c:out value='${line.supplyId}'/>" data-supply-option>
                                <c:forEach var="option" items="${options}">
                                    <option value="<c:out value='${option.itemId}'/>" ${option.itemId eq line.itemId ? 'selected' : ''}><c:out value="${option.attribute1}"/> · <fmt:formatNumber value="${option.listPrice}" pattern="#,##0"/>원<c:if test="${not empty option.attribute2}"> · <c:out value="${option.attribute2}"/></c:if></option>
                                </c:forEach>
                            </select>
                        </c:if>
                        <p>상품 단가 ·
                            <c:choose>
                                <c:when test="${line.unitPrice ne null}"><fmt:formatNumber value="${line.unitPrice}" pattern="#,##0"/>원</c:when>
                                <c:otherwise>미산정</c:otherwise>
                            </c:choose>
                        </p>
                        <details class="source-details">
                            <summary>상품 정보</summary>
                        <p>규격 · <c:out value="${empty line.specification ? '확인되지 않음' : line.specification}"/></p>
                        <p>연결 상품 ·
                            <c:choose>
                                <c:when test="${not empty line.itemId}">
                                    <a href="<c:out value='${itemUrl}'/>">
                                        <c:if test="${demoItem}">시연용 가상 상품 · </c:if><c:out value="${line.itemId}"/>
                                    </a>
                                </c:when>
                                <c:when test="${line.mappingState eq 'INVALID'}">연결 상품 불일치 또는 조회 불가</c:when>
                                <c:otherwise>연결 상품 없음</c:otherwise>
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
                                <c:when test="${demoItem and saleStatuses[line.supplyId] eq 'SELLABLE'}">시연 전용</c:when>
                                <c:when test="${saleStatuses[line.supplyId] eq 'SELLABLE'}">판매 가능</c:when>
                                <c:when test="${saleStatuses[line.supplyId] eq 'NOT_FOR_SALE'}">판매 불가</c:when>
                                <c:otherwise>미확정</c:otherwise>
                            </c:choose>
                        </p>
                        </details>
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
                                <c:when test="${line.estimatedAmount ne null}"><fmt:formatNumber value="${line.estimatedAmount}" pattern="#,##0"/>원 (<c:out value="${line.purchaseQuantity}"/>개)</c:when>
                                <c:when test="${line.mappingState ne 'VERIFIED'}">미산정 (상품 매핑 미확인)</c:when>
                                <c:when test="${line.costState eq 'DUPLICATE_ITEM'}">미산정 (연결 상품 중복)</c:when>
                                <c:otherwise>미산정 (단가 미확인)</c:otherwise>
                            </c:choose>
                        </p>
                        <c:if test="${not empty line.itemId and line.unitPrice ne null and saleStatuses[line.supplyId] eq 'SELLABLE' and line.stockState ne 'OUT_OF_STOCK' and line.stockState ne 'UNKNOWN'}">
                            <c:if test="${fn:length(options) le 1}">
                                <input type="hidden" name="cartItem.<c:out value='${line.supplyId}'/>" value="<c:out value='${line.itemId}'/>">
                            </c:if>
                            <input type="hidden" name="cartPrice.<c:out value='${line.supplyId}'/>" value="<c:out value='${line.unitPrice}'/>" data-cart-price>
                            <label>
                                <input type="checkbox" name="cartSupplyIds" value="<c:out value='${line.supplyId}'/>"
                                    ${not line.owned and (cartSelectedItems eq null or cartSelectedItems[line.supplyId] eq line.itemId) ? 'checked' : ''}>
                                장바구니에 담을 상품으로 선택
                            </label>
                            <p>구매 수량 · <output data-cart-quantity><c:out value="${line.purchaseQuantity}"/></output>개</p>
                        </c:if>
                    </fieldset>
                </c:forEach>
                </div>
                <div class="total-bar">
                <button type="submit" class="secondary">예상 비용 다시 계산</button>
                <c:if test="${empty cartConfirmation}">
                    <p>선택 상품 예상 비용 · <output id="selectedSupplyTotal">미선택</output></p>
                    <noscript><p>선택한 상품의 금액은 각 준비물의 예상 비용에서 확인할 수 있습니다.</p></noscript>
                    <button id="addSelectedSupplies" type="submit" formaction="${supplyCartUrl}">선택한 준비물 장바구니에 담기</button>
                </c:if>
                </div>
            </form>
            <p><a href="<c:url value='/catalog/supplies'/>">용품 더 보기</a> · <a href="<c:url value='/cart'/>">기존 장바구니 보기</a></p>
            <section aria-labelledby="supplyTotal">
                <h2 id="supplyTotal">전체 예상 비용</h2>
                <c:choose>
                    <c:when test="${estimate.completeTotal ne null}">
                        <p>총액 · <strong><fmt:formatNumber value="${estimate.completeTotal}" pattern="#,##0"/>원</strong></p>
                    </c:when>
                    <c:otherwise>
                        <p>총액 미산정 · <c:out value="${fn:length(estimate.unpricedSupplyIds)}"/>개 항목의 비용을 확인할 수 없습니다.</p>
                        <c:if test="${estimate.calculatedRequiredSubtotal ne null}">
                            <p>확인된 금액의 부분 합계 · <strong><fmt:formatNumber value="${estimate.calculatedRequiredSubtotal}" pattern="#,##0"/>원</strong></p>
                        </c:if>
                    </c:otherwise>
                </c:choose>
            </section>
            <script defer src="<c:url value='/js/adopt-supplies.js'/>"></script>
        </c:otherwise>
    </c:choose>
</main>

<%@ include file="../common/IncludeBottom.jsp"%>
