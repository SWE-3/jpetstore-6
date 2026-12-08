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
<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c"%>
<%@ taglib uri="http://java.sun.com/jsp/jstl/fmt" prefix="fmt"%>

<!DOCTYPE html>
<html lang="${(adoptPage or homePage or suppliesPage) ? 'ko' : 'en'}">
<head>
    <meta charset="UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1" />
    <title>JPetAIdopt</title>
    <%-- Pretendard(OFL) 웹 글꼴. 연결 실패 시 시스템 글꼴 사용 --%>
    <link rel="stylesheet" href="https://cdn.jsdelivr.net/gh/orioncactus/pretendard@v1.3.9/dist/web/variable/pretendardvariable-dynamic-subset.min.css" />
    <link rel="stylesheet" href="${pageContext.request.contextPath}/css/jpetstore.css?v=ui-button-spacing-1" media="screen" />
    <c:if test="${homePage}">
        <link rel="stylesheet" href="${pageContext.request.contextPath}/css/homepage.css?v=ui-font-1" />
    </c:if>
    <meta http-equiv="Cache-Control" content="max-age=0" />
    <meta http-equiv="Cache-Control" content="no-cache" />
    <meta http-equiv="expires" content="0" />
    <meta http-equiv="Expires" content="Tue, 01 Jan 1980 1:00:00 GMT" />
    <meta http-equiv="Pragma" content="no-cache" />
</head>

<body class="site-page${adoptPage ? ' adopt-page' : ''}">

    <header id="Header" lang="ko">
        <div class="site-header-inner">
            <div id="Logo">
                <div id="LogoContent">
                    <a href="${pageContext.request.contextPath}/catalog" aria-label="JPetAIdopt 홈">
                        <svg class="brand-mark" viewBox="0 0 32 32" fill="currentColor" aria-hidden="true" focusable="false">
                            <ellipse cx="6.5" cy="12" rx="3" ry="4.2" transform="rotate(-24 6.5 12)" />
                            <ellipse cx="13" cy="7.5" rx="3" ry="4.2" transform="rotate(-8 13 7.5)" />
                            <ellipse cx="20" cy="7.5" rx="3" ry="4.2" transform="rotate(8 20 7.5)" />
                            <ellipse cx="26" cy="12" rx="3" ry="4.2" transform="rotate(24 26 12)" />
                            <path d="M16 13c-3.4 0-5.1 3.4-8.3 6.2C3.6 22.8 5.4 28 9.4 28c2.4 0 4.1-1.7 6.6-1.7s4.2 1.7 6.6 1.7c4 0 5.8-5.2 1.7-8.8C21.1 16.4 19.4 13 16 13Z" />
                        </svg>
                    </a>
                    <span aria-hidden="true">JPetAIdopt</span>
                </div>
            </div>

            <div id="Search" role="search">
                <div id="SearchContent">
                    <form method="get" action="${pageContext.request.contextPath}/catalog/searchProducts">
                        <input type="text" name="keyword" aria-label="상품 검색" placeholder="상품 이름을 검색하세요" />
                        <input type="submit" name="searchProducts" value="검색" />
                    </form>
                </div>
            </div>

            <nav id="Menu" aria-label="계정 및 장바구니">
                <div id="MenuContent">
                    <c:choose>
                        <c:when test="${sessionScope.accountBean == null || !sessionScope.accountBean.authenticated}">
                            <a href="${pageContext.request.contextPath}/account" lang="en">Sign In</a>
                        </c:when>
                        <c:otherwise>
                            <a href="${pageContext.request.contextPath}/account/signoff" lang="en">Sign Out</a>
                            <a href="${pageContext.request.contextPath}/account/edit" lang="en">My Account</a>
                        </c:otherwise>
                    </c:choose>
                    <a class="cart-link" href="${pageContext.request.contextPath}/cart">
                        <img name="img_cart" src="${pageContext.request.contextPath}/images/cart-jpetaidopt.svg" alt="" width="18" height="18" />
                        장바구니
                    </a>
                    <a class="help-link" href="${pageContext.request.contextPath}/help.html" aria-label="도움말">도움말</a>
                </div>
            </nav>
        </div>

        <nav class="site-navigation" aria-label="입양 및 카탈로그">
            <div class="site-navigation-inner">
                <c:set var="animalBrowseUrl" value="${pageContext.request.contextPath}/catalog" />
                <a class="adopt-link" href="${pageContext.request.contextPath}/adopt/conditions" aria-label="JPetAIdopt 입양 지원" aria-current="${adoptPage ? 'true' : 'false'}">JPetAIdopt</a>
                <a href="${homePage ? '' : animalBrowseUrl}#animal-categories" aria-current="${homePage ? 'true' : 'false'}">동물 살펴보기</a>
                <a href="${pageContext.request.contextPath}/catalog/supplies" aria-current="${suppliesPage ? 'page' : 'false'}">동물 용품</a>
            </div>
        </nav>
    </header>

    <div id="Content">
        <c:if test="${not empty message}">
            <ul class="messages"><li><c:choose>
                <c:when test="${message eq 'Thank you, your order has been submitted.'}">주문이 접수되었습니다.</c:when>
                <c:otherwise><c:out value="${message}" /></c:otherwise>
            </c:choose></li></ul>
        </c:if>
