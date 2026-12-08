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
<%@ include file="../catalog/IncludeAnimalCategories.jspf"%>
<div id="Catalog" class="shop-page account-page" lang="ko">
    <nav class="shop-path" aria-label="현재 위치"><a href="${pageContext.request.contextPath}/catalog">홈</a><a href="${pageContext.request.contextPath}/account">로그인</a><span aria-current="page">회원가입</span></nav>
    <header class="shop-heading registration-heading">
        <h1>회원가입</h1>
        <p>JPetAIdopt에서 반려동물과 함께할 일상을 준비해 보세요.</p>
    </header>
    <form method="post" action="${pageContext.request.contextPath}/account/new" class="registration-form">
        <fieldset>
            <legend>계정 정보</legend>
            <div class="account-fields">
                <div class="account-field">
                    <label for="register-username">아이디</label>
                    <input id="register-username" type="text" name="username" autocomplete="username" />
                </div>
                <div class="account-field">
                    <label for="register-password">새 비밀번호</label>
                    <input id="register-password" type="password" name="password" autocomplete="new-password" />
                </div>
                <div class="account-field">
                    <label for="register-repeatedPassword">비밀번호 확인</label>
                    <input id="register-repeatedPassword" type="password" name="repeatedPassword" autocomplete="new-password" />
                </div>
            </div>
        </fieldset>
        <fieldset>
            <legend>기본 정보</legend>
            <div class="account-fields">
                <div class="account-field">
                    <label for="register-firstName">이름</label>
                    <input id="register-firstName" type="text" name="firstName" autocomplete="given-name" value="<c:out value='${account.firstName}'/>" />
                </div>
                <div class="account-field">
                    <label for="register-lastName">성</label>
                    <input id="register-lastName" type="text" name="lastName" autocomplete="family-name" value="<c:out value='${account.lastName}'/>" />
                </div>
                <div class="account-field">
                    <label for="register-email">이메일</label>
                    <input id="register-email" type="text" name="email" autocomplete="email" value="<c:out value='${account.email}'/>" />
                </div>
                <div class="account-field">
                    <label for="register-phone">전화번호</label>
                    <input id="register-phone" type="text" name="phone" autocomplete="tel" value="<c:out value='${account.phone}'/>" />
                </div>
            </div>
        </fieldset>
        <fieldset>
            <legend>주소</legend>
            <div class="account-fields">
                <div class="account-field">
                    <label for="register-address1">기본 주소</label>
                    <input id="register-address1" type="text" name="address1" autocomplete="address-line1" value="<c:out value='${account.address1}'/>" />
                </div>
                <div class="account-field">
                    <label for="register-address2">상세 주소</label>
                    <input id="register-address2" type="text" name="address2" autocomplete="address-line2" value="<c:out value='${account.address2}'/>" />
                </div>
                <div class="account-field">
                    <label for="register-city">시·군·구</label>
                    <input id="register-city" type="text" name="city" autocomplete="address-level2" value="<c:out value='${account.city}'/>" />
                </div>
                <div class="account-field">
                    <label for="register-state">시·도</label>
                    <input id="register-state" type="text" name="state" autocomplete="address-level1" value="<c:out value='${account.state}'/>" />
                </div>
                <div class="account-field">
                    <label for="register-zip">우편번호</label>
                    <input id="register-zip" type="text" name="zip" autocomplete="postal-code" value="<c:out value='${account.zip}'/>" />
                </div>
                <div class="account-field">
                    <label for="register-country">국가</label>
                    <input id="register-country" type="text" name="country" autocomplete="country-name" value="<c:out value='${account.country}'/>" />
                </div>
            </div>
        </fieldset>
        <fieldset>
            <legend>서비스 설정</legend>
            <div class="account-fields">
                <div class="account-field">
                    <label for="register-language">표시 언어</label>
                    <select id="register-language" name="languagePreference">
                        <c:forEach var="lang" items="${languages}">
                            <option value="<c:out value='${lang}'/>" <c:if test="${account.languagePreference == lang}">selected</c:if>><c:out value="${lang}" /></option>
                        </c:forEach>
                    </select>
                </div>
                <div class="account-field">
                    <label for="register-category">관심 동물</label>
                    <select id="register-category" name="favouriteCategoryId">
                        <c:forEach var="cat" items="${categories}">
                            <option value="<c:out value='${cat}'/>" <c:if test="${account.favouriteCategoryId == cat}">selected</c:if>><c:out value="${empty animalCategories[cat] ? cat : animalCategories[cat]}" /></option>
                        </c:forEach>
                    </select>
                </div>
                <label class="account-option"><input type="checkbox" name="listOption" value="true" <c:if test="${account.listOption}">checked</c:if> /> 관심 동물 목록 표시</label>
                <label class="account-option"><input type="checkbox" name="bannerOption" value="true" <c:if test="${account.bannerOption}">checked</c:if> /> 관심 동물 배너 표시</label>
            </div>
        </fieldset>
        <button type="submit" name="newAccount" value="Save Account Information">회원가입</button>
    </form>
</div>
<%@ include file="../common/IncludeBottom.jsp"%>
