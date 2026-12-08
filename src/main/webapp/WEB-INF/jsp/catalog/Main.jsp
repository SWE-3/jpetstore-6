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
<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c" %>
<c:set var="homePage" value="${true}" />
<%@ include file="../common/IncludeTop.jsp" %>

<main class="home-page">
    <section class="home-hero" aria-labelledby="home-title">
        <div class="home-hero-copy">
            <div id="WelcomeContent"><c:if test="${sessionScope.accountBean != null && sessionScope.accountBean.authenticated}"><p lang="en">Welcome <c:out value="${sessionScope.accountBean.account.firstName}" />!</p></c:if></div>
            <p class="home-eyebrow">반려동물과 함께하는 따뜻한 일상</p>
            <h1 id="home-title">새로운 가족을<br />만나는 첫걸음.</h1>
            <p>나의 생활 환경에 맞는 반려동물을 찾고,<br class="home-desktop-break" /> 함께할 일상을 준비해 보세요.</p>
            <a class="Button home-cta" href="<c:url value='/adopt/conditions' />">입양 지원 시작하기 <span aria-hidden="true">→</span></a>
        </div>
        <img class="home-hero-image" src="<c:url value='/images/home/companions.jpg' />" width="1200" height="800" fetchpriority="high" alt="햇살이 드는 집에서 함께 쉬는 강아지와 고양이" />
    </section>

    <section class="home-section" id="animal-categories" aria-labelledby="category-title" tabindex="-1">
        <h2 id="category-title">어떤 반려동물을 만나고 싶으신가요?</h2>
        <p>관심 있는 반려동물의 종류를 둘러보세요.</p>
        <div class="home-categories">
            <a href="<c:url value='/catalog/viewCategory'><c:param name='categoryId' value='FISH' /></c:url>">
                <img src="<c:url value='/images/home/fish.jpg' />" width="480" height="480" loading="lazy" alt="" />
                <span>어류 <span aria-hidden="true">→</span></span>
            </a>
            <a href="<c:url value='/catalog/viewCategory'><c:param name='categoryId' value='DOGS' /></c:url>">
                <img src="<c:url value='/images/home/dogs.jpg' />" width="480" height="480" loading="lazy" alt="" />
                <span>강아지 <span aria-hidden="true">→</span></span>
            </a>
            <a href="<c:url value='/catalog/viewCategory'><c:param name='categoryId' value='REPTILES' /></c:url>">
                <img src="<c:url value='/images/home/reptiles.jpg' />" width="480" height="480" loading="lazy" alt="" />
                <span>파충류 <span aria-hidden="true">→</span></span>
            </a>
            <a href="<c:url value='/catalog/viewCategory'><c:param name='categoryId' value='CATS' /></c:url>">
                <img src="<c:url value='/images/home/cats.jpg' />" width="480" height="480" loading="lazy" alt="" />
                <span>고양이 <span aria-hidden="true">→</span></span>
            </a>
            <a href="<c:url value='/catalog/viewCategory'><c:param name='categoryId' value='BIRDS' /></c:url>">
                <img src="<c:url value='/images/home/birds.jpg' />" width="480" height="480" loading="lazy" alt="" />
                <span>앵무새 <span aria-hidden="true">→</span></span>
            </a>
        </div>
    </section>

    <section class="home-section home-process" aria-labelledby="process-title">
        <h2 id="process-title">나에게 맞는 반려동물 찾기</h2>
        <p>함께하는 일상을 위한 입양 준비</p>
        <ol>
            <li>
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 10l9-7 9 7v10H3z M9 20v-6h6v6" /></svg>
                <h3>생활 조건 입력</h3>
                <p>생활 공간과 돌봄 환경을 알려주세요.</p>
            </li>
            <li>
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 21l-8-8a5 5 0 0 1 8-6 5 5 0 0 1 8 6z" /></svg>
                <h3>반려동물 추천 및 선택</h3>
                <p>입력한 생활 조건에 맞는 동물을 확인하고 선택해 보세요.</p>
            </li>
            <li>
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 6h5l2-3h4l2 3h5v14H3z" /><circle cx="12" cy="13" r="3" /></svg>
                <h3>집 사진 등록</h3>
                <p>원하시면 함께할 공간의 사진을 등록해 보세요.</p>
            </li>
        </ol>
        <a class="Button home-cta" href="<c:url value='/adopt/conditions' />">나에게 맞는 반려동물 찾기 <span aria-hidden="true">→</span></a>
    </section>
</main>

<%@ include file="../common/IncludeBottom.jsp" %>
