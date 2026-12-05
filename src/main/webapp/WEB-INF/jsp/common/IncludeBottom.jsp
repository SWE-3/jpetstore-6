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
</div>

<footer id="Footer" lang="ko">
    <div class="site-footer-inner">
        <div id="PoweredBy">
            <strong><img src="<c:url value='/images/paw-jpetaidopt.svg' />" width="24" height="24" alt="" /> JPetAIdopt</strong>
            <p>반려동물과 함께하는 따뜻한 일상</p>
        </div>
        <nav class="footer-links" aria-label="서비스 탐색">
            <strong>서비스 탐색</strong>
            <a href="<c:url value='/adopt/conditions' />">입양 지원</a>
            <a href="<c:url value='/catalog' />">상품 탐색</a>
        </nav>
        <nav class="footer-links" aria-label="이용 안내">
            <strong>이용 안내</strong>
            <a href="<c:url value='/help.html' />">도움말</a>
            <a href="<c:url value='/cart' />">장바구니</a>
        </nav>
        <div id="Banner"><c:if test="${sessionScope.accountBean != null }">
            <c:if test="${sessionScope.accountBean.authenticated}">
                <c:if test="${sessionScope.accountBean.account.bannerOption}">
                    ${sessionScope.accountBean.account.bannerName}
                </c:if>
            </c:if>
        </c:if></div>
        <p class="footer-credit">기반 프로젝트 <a href="http://www.mybatis.org">MyBatis JPetStore</a> · Apache License 2.0</p>
    </div>
</footer>

</body>
</html>
