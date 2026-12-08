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
<div id="Catalog" class="shop-page account-page" lang="ko">
    <div class="signin-layout">
        <section class="signin-brand" aria-labelledby="signin-brand-title">
            <div class="signin-brand-copy">
                <span class="signin-wordmark">JPetAIdopt</span>
                <h2 id="signin-brand-title">반려동물과 함께하는<br />따뜻한 일상</h2>
                <p>새로운 가족을 만나는 여정을 함께하세요.</p>
            </div>
            <img src="${pageContext.request.contextPath}/images/home/companions.jpg" alt="함께 쉬고 있는 강아지와 고양이" />
        </section>
        <section class="signin-form" aria-labelledby="signin-title">
            <h1 id="signin-title">로그인</h1>
            <p>아이디와 비밀번호를 입력해 주세요.</p>
            <form method="post" action="${pageContext.request.contextPath}/account/signon">
                <label for="signin-username">아이디</label>
                <input id="signin-username" type="text" name="username" value="j2ee" autocomplete="username" />
                <label for="signin-password">비밀번호</label>
                <input id="signin-password" type="password" name="password" value="j2ee" autocomplete="current-password" />
                <button type="submit" name="signon" value="Login">로그인</button>
            </form>
            <p class="signin-register">아직 회원이 아니신가요? <a href="${pageContext.request.contextPath}/account/new">회원가입</a></p>
        </section>
    </div>
</div>
<%@ include file="../common/IncludeBottom.jsp"%>
