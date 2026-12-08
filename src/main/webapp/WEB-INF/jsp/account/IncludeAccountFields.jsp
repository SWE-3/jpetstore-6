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
        <fieldset>
            <legend>기본 정보</legend>
            <div class="account-fields">
                <div class="account-field">
                    <label for="edit-firstName">이름</label>
                    <input id="edit-firstName" type="text" name="firstName" autocomplete="given-name" value="<c:out value='${account.firstName}'/>" />
                </div>
                <div class="account-field">
                    <label for="edit-lastName">성</label>
                    <input id="edit-lastName" type="text" name="lastName" autocomplete="family-name" value="<c:out value='${account.lastName}'/>" />
                </div>
                <div class="account-field">
                    <label for="edit-email">이메일</label>
                    <input id="edit-email" type="text" name="email" autocomplete="email" value="<c:out value='${account.email}'/>" />
                </div>
                <div class="account-field">
                    <label for="edit-phone">전화번호</label>
                    <input id="edit-phone" type="text" name="phone" autocomplete="tel" value="<c:out value='${account.phone}'/>" />
                </div>
            </div>
        </fieldset>
        <fieldset>
            <legend>주소 정보</legend>
            <div class="account-fields">
                <div class="account-field form-wide">
                    <label for="edit-address1">기본 주소</label>
                    <input id="edit-address1" type="text" name="address1" autocomplete="address-line1" value="<c:out value='${account.address1}'/>" />
                </div>
                <div class="account-field form-wide">
                    <label for="edit-address2">상세 주소</label>
                    <input id="edit-address2" type="text" name="address2" autocomplete="address-line2" value="<c:out value='${account.address2}'/>" />
                </div>
                <div class="account-field">
                    <label for="edit-city">시·군·구 또는 도시</label>
                    <input id="edit-city" type="text" name="city" autocomplete="address-level2" value="<c:out value='${account.city}'/>" />
                </div>
                <div class="account-field">
                    <label for="edit-state">시·도 또는 주</label>
                    <input id="edit-state" type="text" name="state" autocomplete="address-level1" value="<c:out value='${account.state}'/>" />
                </div>
                <div class="account-field">
                    <label for="edit-zip">우편번호</label>
                    <input id="edit-zip" type="text" name="zip" autocomplete="postal-code" value="<c:out value='${account.zip}'/>" />
                </div>
                <div class="account-field">
                    <label for="edit-country">국가</label>
                    <input id="edit-country" type="text" name="country" autocomplete="country-name" value="<c:out value='${account.country}'/>" />
                </div>
            </div>
        </fieldset>
        <fieldset>
            <legend>서비스 이용 설정</legend>
            <div class="account-fields">
                <div class="account-field">
                    <label for="edit-language">표시 언어</label>
                    <select id="edit-language" name="languagePreference">
                        <c:forEach var="lang" items="${languages}">
                            <option value="<c:out value='${lang}'/>" <c:if test="${account.languagePreference == lang}">selected</c:if>><c:out value="${lang}" /></option>
                        </c:forEach>
                    </select>
                </div>
                <div class="account-field">
                    <label for="edit-category">관심 동물</label>
                    <select id="edit-category" name="favouriteCategoryId">
                        <c:forEach var="cat" items="${categories}">
                            <option value="<c:out value='${cat}'/>" <c:if test="${account.favouriteCategoryId == cat}">selected</c:if>><c:out value="${empty animalCategories[cat] ? cat : animalCategories[cat]}" /></option>
                        </c:forEach>
                    </select>
                </div>
                <label class="account-option"><input type="checkbox" name="listOption" value="true" <c:if test="${account.listOption}">checked</c:if> /> 관심 동물 목록 표시</label>
                <label class="account-option"><input type="checkbox" name="bannerOption" value="true" <c:if test="${account.bannerOption}">checked</c:if> /> 관심 동물 배너 표시</label>
            </div>
        </fieldset>
