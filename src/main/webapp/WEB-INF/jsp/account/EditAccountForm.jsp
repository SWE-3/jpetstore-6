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

<%@ include file="../catalog/IncludeAnimalCategories.jspf"%>
<div id="Catalog" class="shop-page account-page account-edit final-page" lang="ko">
    <nav class="shop-path" aria-label="현재 위치"><a href="${pageContext.request.contextPath}/catalog">홈</a><span aria-current="page">회원 정보 수정</span></nav>
    <header class="shop-heading"><h1>회원 정보 수정</h1><p>연락처, 주소와 관심 동물 설정을 관리하세요.</p></header>
    <nav class="shop-categories" aria-label="계정 메뉴"><a aria-current="page" href="./edit">회원 정보</a><a href="../order/list">주문 내역</a></nav>
    <form class="registration-form" method="post" action="${pageContext.request.contextPath}/account/edit">
        <input type="hidden" name="username" value="<c:out value='${account.username}'/>" />

        <fieldset>
            <legend>계정 정보</legend>
            <p>아이디 <strong><c:out value="${account.username}" /></strong></p>
            <div class="account-fields">
                <div class="account-field"><label for="edit-password">새 비밀번호</label><input id="edit-password" type="password" name="password" autocomplete="new-password" /></div>
                <div class="account-field"><label for="edit-repeat">새 비밀번호 확인</label><input id="edit-repeat" type="password" name="repeatedPassword" autocomplete="new-password" /></div>
            </div>
        </fieldset>

        <%@ include file="IncludeAccountFields.jsp"%>

        <button type="submit" name="editAccount" value="Save Account Information">변경 사항 저장</button>

    </form>
    <p><a href="<c:url value='/adopt/history'/>">입양 결과 보관함</a></p>
</div>
<%@ include file="../common/IncludeBottom.jsp"%>
