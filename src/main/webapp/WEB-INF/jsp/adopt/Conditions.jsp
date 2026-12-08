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
<%@ include file="../common/IncludeTop.jsp"%>
<%@ taglib uri="http://www.springframework.org/tags/form" prefix="form"%>
<%@ taglib uri="http://java.sun.com/jsp/jstl/functions" prefix="fn"%>
<%@ taglib uri="http://www.springframework.org/tags" prefix="spring"%>
<%@ taglib uri="http://java.sun.com/jsp/jstl/fmt" prefix="fmt"%>
<spring:htmlEscape defaultHtmlEscape="true"/>

<%@ include file="../catalog/IncludeAnimalCategories.jspf"%>
<main id="Catalog" class="adopt-content final-adopt conditions-page" lang="ko">
    <header class="shop-heading"><h1>나에게 맞는 반려동물 찾기</h1><p>생활 환경과 돌봄 조건을 알려주시면 적합한 반려동물을 찾는 데 도움을 드립니다.</p></header>
    <ol class="order-progress" aria-label="입양 지원 단계">
        <li aria-current="step">생활 조건 입력</li><li>추천 및 동물 선택</li><li>입양 준비</li>
    </ol>
    <c:if test="${not empty adoptNotice}">
        <p role="status"><c:out value="${adoptNotice}"/></p>
    </c:if>
    <c:url var="conditionsAction" value="/adopt/conditions"/>
    <form:form method="post" action="${conditionsAction}" cssClass="living-conditions-form" modelAttribute="livingConditions" acceptCharset="UTF-8" enctype="multipart/form-data">
        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>"/>
        <spring:hasBindErrors name="livingConditions">
            <p role="alert">아래에 표시된 입력 오류를 확인해 주세요.</p>
        </spring:hasBindErrors>
        <form:errors path="" cssClass="adopt-error"/>

        <fieldset>
            <legend data-icon="home">어디에서 함께 지내나요?</legend>
            <label for="space">공간 설명</label>
            <form:input path="space" maxlength="${spaceLimit}" placeholder="예: 거실 한쪽"/>
            <form:errors path="space" cssClass="adopt-error"/>
            <div class="adopt-fields">
                <div>
                    <label for="width">가로 m (선택)</label>
                    <form:input path="width" type="number" min="0.01" max="100" step="0.01" inputmode="decimal" aria-describedby="dimension-help"/>
                    <form:errors path="width" cssClass="adopt-error"/>
                </div>
                <div>
                    <label for="depth">세로 m (선택)</label>
                    <form:input path="depth" type="number" min="0.01" max="100" step="0.01" inputmode="decimal" aria-describedby="dimension-help"/>
                    <form:errors path="depth" cssClass="adopt-error"/>
                </div>
                <form:hidden path="unit"/>
                <form:errors path="unit" cssClass="adopt-error"/>
            </div>
            <p id="dimension-help" class="field-help">가로와 세로는 함께 입력해 주세요. 최대 100m, 소수 둘째 자리까지입니다.</p>
        </fieldset>

        <fieldset>
            <legend data-icon="clock">얼마나 돌볼 수 있나요?</legend>
            <label for="careHours">하루 돌봄 시간</label>
            <form:input path="careHours" type="number" min="0" max="24" step="any" inputmode="decimal" aria-describedby="care-help"/>
            <p id="care-help" class="field-help">시간 단위입니다. 30분은 0.5, 1시간 30분은 1.5로 입력해 주세요.</p>
            <form:errors path="careHours" cssClass="adopt-error"/>
            <form:errors path="careMinutes" cssClass="adopt-error"/>
            <p id="canWalk-label" class="field-label">산책을 할 수 있나요?</p>
            <div class="choice" role="radiogroup" aria-labelledby="canWalk-label">
                <label><form:radiobutton path="canWalk" value="true" id="canWalk-true" required="required"/><span>가능해요</span></label>
                <label><form:radiobutton path="canWalk" value="false" id="canWalk-false"/><span>어려워요</span></label>
            </div>
            <form:errors path="canWalk" cssClass="adopt-error"/>
        </fieldset>

        <fieldset>
            <legend data-icon="paw">지금 키우는 반려동물이 있나요?</legend>
            <div class="choice" role="radiogroup" aria-label="현재 키우는 반려동물">
                <label><form:radiobutton path="hasPets" value="true" id="hasPets-true" required="required"/><span>있어요</span></label>
                <label><form:radiobutton path="hasPets" value="false" id="hasPets-false"/><span>없어요</span></label>
            </div>
            <form:errors path="hasPets" cssClass="adopt-error"/>
            <div class="pet-kinds">
                <label for="petKinds">어떤 동물인가요?</label>
                <form:input path="petKinds" maxlength="${petKindsLimit}" placeholder="예: 고양이, 금붕어" disabled="${livingConditions.hasPets eq false}"/>
                <form:errors path="petKinds" cssClass="adopt-error"/>
            </div>
        </fieldset>

        <fieldset>
            <legend data-icon="wind">가족 중에 털·깃털 알레르기가 있나요?</legend>
            <p class="field-help">있으면 강아지·고양이·새는 추천하지 않아요.</p>
            <div class="choice" role="radiogroup" aria-label="가족 중에 털·깃털 알레르기가 있나요?">
                <label><form:radiobutton path="hasAllergy" value="true" id="hasAllergy-true" required="required"/><span>있어요</span></label>
                <label><form:radiobutton path="hasAllergy" value="false" id="hasAllergy-false"/><span>없어요</span></label>
            </div>
            <form:errors path="hasAllergy" cssClass="adopt-error"/>
        </fieldset>

        <fieldset>
            <legend data-icon="child">5세 미만 아이와 함께 사나요?</legend>
            <p class="field-help">네라면 살모넬라 위험이 있는 파충류는 추천하지 않아요.</p>
            <div class="choice" role="radiogroup" aria-label="5세 미만 아이와 함께 사나요?">
                <label><form:radiobutton path="hasYoungChild" value="true" id="hasYoungChild-true" required="required"/><span>네</span></label>
                <label><form:radiobutton path="hasYoungChild" value="false" id="hasYoungChild-false"/><span>아니요</span></label>
            </div>
            <form:errors path="hasYoungChild" cssClass="adopt-error"/>
        </fieldset>

        <fieldset>
            <legend data-icon="sound">소리가 조용해야 하는 집인가요?</legend>
            <p class="field-help">네라면 짖거나 우는 강아지·새는 추천하지 않아요.</p>
            <div class="choice" role="radiogroup" aria-label="소리가 조용해야 하는 집인가요?">
                <label><form:radiobutton path="needsQuiet" value="true" id="needsQuiet-true" required="required"/><span>네</span></label>
                <label><form:radiobutton path="needsQuiet" value="false" id="needsQuiet-false"/><span>아니요</span></label>
            </div>
            <form:errors path="needsQuiet" cssClass="adopt-error"/>
        </fieldset>

        <fieldset>
            <legend data-icon="heart">끌리는 동물이 있나요? (선택)</legend>
            <p class="field-help">여러 개를 고를 수 있어요. 조건에 맞는 동물 중에서 먼저 보여 드립니다.</p>
            <form:errors path="preferredCategoryIds" cssClass="adopt-error"/>
            <div class="adopt-categories">
                <c:forEach var="category" items="${animalOptions}" varStatus="group">
                    <c:if test="${category.key.categoryId eq 'FISH' or category.key.categoryId eq 'DOGS' or category.key.categoryId eq 'CATS' or category.key.categoryId eq 'REPTILES' or category.key.categoryId eq 'BIRDS'}">
                        <label class="adopt-category">
                            <form:checkbox path="preferredCategoryIds" value="${category.key.categoryId}" id="category-${group.index}"/>
                            <img src="<c:url value='/images/home/${fn:toLowerCase(category.key.categoryId)}.jpg'/>" alt="" width="160" height="104"/>
                            <span class="category-name"><c:out value="${animalCategories[category.key.categoryId]}"/></span>
                        </label>
                    </c:if>
                </c:forEach>
            </div>
            <p id="category-status" role="status">선택한 반려동물이 없습니다.</p>
        </fieldset>

        <fieldset>
            <legend data-icon="note">더 알려주실 점이 있나요? (선택)</legend>
            <label for="additionalConditions">고려할 생활 조건</label>
        <form:textarea path="additionalConditions" rows="4" maxlength="${notesLimit}"
                       placeholder="예: 소음이 적은 동물을 선호합니다. 털 빠짐이 적었으면 좋겠습니다. 야간에는 돌봄이 어렵습니다."/>
        <form:errors path="additionalConditions" cssClass="adopt-error"/>
        </fieldset>

        <fieldset class="conditions-photo">
            <legend data-icon="camera">집 사진을 올려 볼까요? (선택)</legend>
            <p id="photo-help" class="field-help">고른 동물이 우리 집에 있는 모습을 합성해 볼 때 사용합니다. 합성을 시작할 때 외부 AI 전송 동의를 따로 받습니다.</p>
            <p class="field-help"><c:out value="${fn:toUpperCase(fn:replace(fn:replace(acceptedTypes, 'image/', ''), ',', ', '))}"/> 형식, 최대 <fmt:formatNumber value="${maxBytes / 1048576}" maxFractionDigits="1"/>MB</p>
            <%@ include file="IncludePhotoPrivacy.jspf"%>
            <label for="conditionPhoto">사진 선택 또는 교체</label>
            <input id="conditionPhoto" type="file" name="photo" accept="<c:out value='${acceptedTypes}'/>"
                   data-max-bytes="<c:out value='${maxBytes}'/>" aria-describedby="photo-help photo-status"/>
            <c:choose>
                <c:when test="${not empty photo}">
                    <c:url var="originalPhotoUrl" value="/adopt/photo/original/${photo.id}"/>
                    <img id="conditionPhotoPreview" class="adopt-photo-preview" src="${originalPhotoUrl}" alt="집 사진 미리보기"/>
                </c:when>
                <c:otherwise>
                    <img id="conditionPhotoPreview" class="adopt-photo-preview" alt="집 사진 미리보기" hidden/>
                </c:otherwise>
            </c:choose>
            <label><input id="removeConditionPhoto" name="removePhoto" type="checkbox" value="true"/> 사진 삭제 (저장 시 반영)</label>
            <p id="photo-status" role="status"><c:out value="${photoNotice}"/></p>
            <p class="field-help">사진은 조건 저장 시 현재 세션에만 보관됩니다. 교체·삭제·세션 종료 시 제거되며, 입력 오류가 나면 새 사진을 다시 선택해 주세요.</p>
        </fieldset>

        <div class="form-actions"><input type="submit" value="맞는 반려동물 보기"/></div>
    </form:form>
</main>

<c:url var="conditionsScript" value="/js/adopt-conditions.js"><c:param name="v" value="conditions-ux-2"/></c:url>
<script src="${conditionsScript}" defer></script>

<%@ include file="../common/IncludeBottom.jsp"%>
