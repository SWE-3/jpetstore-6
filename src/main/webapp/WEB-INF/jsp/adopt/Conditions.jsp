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
<%@ taglib uri="http://www.springframework.org/tags" prefix="spring"%>
<spring:htmlEscape defaultHtmlEscape="true"/>

<main id="Catalog" class="adopt-content" lang="ko">
    <h1>생활 조건 입력</h1>
    <p>함께할 동물을 찾기 위해 생활 환경을 알려 주세요. 사진 없이도 추천받을 수 있습니다.</p>
    <c:if test="${not empty adoptNotice}">
        <p role="status"><c:out value="${adoptNotice}"/></p>
    </c:if>
    <c:url var="conditionsAction" value="/adopt/conditions"/>
    <form:form method="post" action="${conditionsAction}" modelAttribute="livingConditions" acceptCharset="UTF-8" enctype="multipart/form-data">
        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>"/>
        <spring:hasBindErrors name="livingConditions">
            <p role="alert">아래에 표시된 입력 오류를 확인해 주세요.</p>
        </spring:hasBindErrors>
        <form:errors path="" cssClass="adopt-error"/>

        <fieldset>
            <legend>집 사진 (선택)</legend>
            <p id="photo-help">추후 선택한 동물의 가상 합성 체험에 사용할 사진입니다. 현재 합성 기능은 준비 중이며 외부 AI로 전송하지 않습니다.</p>
            <p>허용 형식: <c:out value="${acceptedTypes}"/> / 최대 <c:out value="${maxBytes}"/>바이트 (기존 임시 제한)</p>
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
            <p>사진은 조건 저장 시 현재 세션에만 보관됩니다. 교체·삭제·세션 종료 시 제거되며, 입력 오류가 나면 새 사진을 다시 선택해 주세요.</p>
        </fieldset>

        <fieldset>
            <legend>동물과 사육 시설을 둘 공간</legend>
            <label for="space">공간 설명 (필수)</label>
            <form:input path="space" maxlength="${spaceLimit}" placeholder="예: 거실 한쪽"/>
            <form:errors path="space" cssClass="adopt-error"/>
            <p id="dimension-help">치수는 선택입니다. 가로와 세로를 함께 m 단위로 입력해 주세요. 0 초과~100m, 소수 둘째 자리까지 입력할 수 있습니다.</p>
            <div class="adopt-fields">
                <div>
                    <label for="width">가로 (m)</label>
                    <form:input path="width" type="number" min="0.01" max="100" step="0.01" inputmode="decimal" aria-describedby="dimension-help"/>
                    <form:errors path="width" cssClass="adopt-error"/>
                </div>
                <div>
                    <label for="depth">세로 (m)</label>
                    <form:input path="depth" type="number" min="0.01" max="100" step="0.01" inputmode="decimal" aria-describedby="dimension-help"/>
                    <form:errors path="depth" cssClass="adopt-error"/>
                </div>
                <form:hidden path="unit"/>
                <form:errors path="unit" cssClass="adopt-error"/>
            </div>
        </fieldset>

        <fieldset>
            <legend>돌봄과 산책</legend>
            <label for="careHours">하루 돌봄 가능 시간 (시간, 필수)</label>
            <form:input path="careHours" type="number" min="0" max="24" step="any" inputmode="decimal" aria-describedby="care-help"/>
            <p id="care-help">0~24시간. 예: 30분은 0.5시간, 1시간 30분은 1.5시간입니다. 추천 계산 시 1분 미만은 버립니다.</p>
            <form:errors path="careHours" cssClass="adopt-error"/>
            <form:errors path="careMinutes" cssClass="adopt-error"/>
            <label for="canWalk">산책 가능 여부 (필수)</label>
            <form:select path="canWalk">
                <form:option value="" label="선택해 주세요"/>
                <form:option value="true" label="가능"/>
                <form:option value="false" label="어려움"/>
            </form:select>
            <form:errors path="canWalk" cssClass="adopt-error"/>
        </fieldset>

        <fieldset>
            <legend>기존 반려동물</legend>
            <label for="hasPets">현재 키우는 반려동물 (필수)</label>
            <form:select path="hasPets">
                <form:option value="" label="선택해 주세요"/>
                <form:option value="true" label="있음"/>
                <form:option value="false" label="없음"/>
            </form:select>
            <form:errors path="hasPets" cssClass="adopt-error"/>
            <label for="petKinds">반려동물 종류 (반려동물이 있을 때 필수)</label>
            <form:input path="petKinds" maxlength="${petKindsLimit}" placeholder="예: 고양이, 금붕어" disabled="${livingConditions.hasPets eq false}"/>
            <form:errors path="petKinds" cssClass="adopt-error"/>
        </fieldset>

        <fieldset>
            <legend>선호 동물 카테고리 (선택)</legend>
            <p>여러 카테고리를 선택할 수 있습니다. 사육 조건을 충족한 동물 중 선호 카테고리를 먼저 보여 줍니다.</p>
            <form:errors path="preferredCategoryIds" cssClass="adopt-error"/>
            <div class="adopt-categories">
                <c:forEach var="category" items="${animalOptions}" varStatus="group">
                    <c:if test="${category.key.categoryId eq 'FISH' or category.key.categoryId eq 'DOGS' or category.key.categoryId eq 'CATS' or category.key.categoryId eq 'REPTILES' or category.key.categoryId eq 'BIRDS'}">
                        <label class="adopt-category">
                            <form:checkbox path="preferredCategoryIds" value="${category.key.categoryId}" id="category-${group.index}"/>
                            <span><c:out value="${category.key.name}"/> (<c:out value="${category.key.categoryId}"/>)</span>
                        </label>
                    </c:if>
                </c:forEach>
            </div>
            <p id="category-status" role="status"></p>
        </fieldset>

        <fieldset>
            <legend>제외 동물 (선택)</legend>
            <p>선호 카테고리 안에서도 제외한 동물은 추천하지 않습니다.</p>
            <form:errors path="preferredAnimalIds" cssClass="adopt-error"/>
            <form:errors path="excludedAnimalIds" cssClass="adopt-error"/>
            <c:if test="${empty animalOptions}">
                <p>현재 선택할 수 있는 동물이 없습니다.</p>
            </c:if>
            <c:forEach var="category" items="${animalOptions}" varStatus="group">
                <details open>
                    <summary><c:out value="${category.key.name}"/></summary>
                    <c:forEach var="animal" items="${category.value}" varStatus="row">
                        <div class="adopt-animal">
                            <span><c:out value="${animal.name}"/></span>
                            <div>
                                <label>
                                    <form:checkbox path="excludedAnimalIds" value="${animal.productId}"
                                                   id="exclude-${group.index}-${row.index}"
                                                   aria-label="${animal.name} 제외"/> 제외
                                </label>
                            </div>
                        </div>
                    </c:forEach>
                </details>
            </c:forEach>
        </fieldset>

        <label for="additionalConditions">추가 생활 조건 (선택)</label>
        <form:textarea path="additionalConditions" rows="4" maxlength="${notesLimit}"
                       placeholder="예: 소음이 적은 동물을 선호합니다. 털 빠짐이 적었으면 좋겠습니다. 야간에는 돌봄이 어렵습니다."/>
        <form:errors path="additionalConditions" cssClass="adopt-error"/>
        <p><input type="submit" value="저장하고 다음 단계로"/></p>
    </form:form>
</main>

<c:url var="conditionsScript" value="/js/adopt-conditions.js"/>
<script src="${conditionsScript}" defer></script>

<%@ include file="../common/IncludeBottom.jsp"%>
