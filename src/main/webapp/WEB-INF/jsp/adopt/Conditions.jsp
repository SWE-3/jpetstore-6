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
    <p>필수로 표시된 항목을 입력해 주세요. 사진은 필요하지 않습니다.</p>
    <c:if test="${not empty adoptNotice}">
        <p role="status"><c:out value="${adoptNotice}"/></p>
    </c:if>
    <c:url var="conditionsAction" value="/adopt/conditions"/>
    <form:form method="post" action="${conditionsAction}" modelAttribute="livingConditions" acceptCharset="UTF-8">
        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>"/>
        <spring:hasBindErrors name="livingConditions">
            <p role="alert">아래에 표시된 입력 오류를 확인해 주세요.</p>
        </spring:hasBindErrors>

        <fieldset>
            <legend>동물과 사육 시설을 둘 공간</legend>
            <label for="space">공간 설명 (필수)</label>
            <form:input path="space" maxlength="${spaceLimit}" placeholder="예: 거실 한쪽"/>
            <form:errors path="space" cssClass="adopt-error"/>
            <p id="dimension-help">치수는 선택입니다. 입력할 경우 가로와 세로를 같은 단위로 입력해 주세요.</p>
            <div class="adopt-fields">
                <div>
                    <label for="width">가로</label>
                    <form:input path="width" inputmode="decimal" aria-describedby="dimension-help"/>
                    <form:errors path="width" cssClass="adopt-error"/>
                </div>
                <div>
                    <label for="depth">세로</label>
                    <form:input path="depth" inputmode="decimal" aria-describedby="dimension-help"/>
                    <form:errors path="depth" cssClass="adopt-error"/>
                </div>
                <div>
                    <label for="unit">치수 단위</label>
                    <form:select path="unit">
                        <form:option value="cm" label="cm"/>
                        <form:option value="m" label="m"/>
                    </form:select>
                    <form:errors path="unit" cssClass="adopt-error"/>
                </div>
            </div>
        </fieldset>

        <fieldset>
            <legend>돌봄과 산책</legend>
            <label for="careMinutes">하루 돌봄 가능 시간 (분, 필수)</label>
            <form:input path="careMinutes" inputmode="numeric"/>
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
            <form:input path="petKinds" maxlength="${petKindsLimit}" placeholder="예: 고양이, 금붕어"/>
            <form:errors path="petKinds" cssClass="adopt-error"/>
        </fieldset>

        <fieldset>
            <legend>선호·제외 동물 (선택)</legend>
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
                                    <form:checkbox path="preferredAnimalIds" value="${animal.productId}"
                                                   id="prefer-${group.index}-${row.index}"
                                                   aria-label="${animal.name} 선호"/> 선호
                                </label>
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
        <form:textarea path="additionalConditions" rows="4" maxlength="${notesLimit}"/>
        <form:errors path="additionalConditions" cssClass="adopt-error"/>
        <p><input type="submit" value="저장하고 다음 단계로"/></p>
    </form:form>
</main>

<%@ include file="../common/IncludeBottom.jsp"%>
