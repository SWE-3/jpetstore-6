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

<main id="Catalog" class="adopt-content final-adopt" lang="ko">
    <header class="shop-heading"><h1>함께할 공간 등록</h1><p>집 사진을 등록하거나 건너뛸 수 있습니다.</p></header>
    <p>선택한 동물 · <c:out value="${animalName}"/></p>
    <p><a href="<c:url value='/adopt/recommendations'/>">동물 선택으로 돌아가기</a></p>
    <p>집 사진은 선택한 동물의 가상 합성 체험을 준비하는 데 사용합니다. 현재 사진을 외부 AI 서버에 전송하지 않습니다. 향후 외부 AI를 연결할 경우 전송 여부와 처리 방식을 별도로 안내할 예정입니다.</p>
    <p>현재 사진은 세션에 임시 저장됩니다. 사진을 삭제하거나 세션이 끝나면 다시 열 수 없습니다.</p>

    <c:if test="${not empty photoNotice}">
        <p role="status"><c:out value="${photoNotice}"/></p>
    </c:if>

    <c:if test="${not empty photo}">
        <h2>원본 사진 미리보기</h2>
        <c:url var="previewUrl" value="/adopt/photo/original/${photo.id}"/>
        <img src="<c:out value='${previewUrl}'/>" alt="업로드한 집 사진" style="max-width: 100%; max-height: 28rem;">
        <c:url var="cancelUrl" value="/adopt/photo/cancel"/>
        <form action="${cancelUrl}" method="post">
            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
            <input type="hidden" name="revision" value="<c:out value='${revision}'/>">
            <button type="submit">저장된 사진 삭제</button>
        </form>
        <section aria-labelledby="compositeHeading">
            <h2 id="compositeHeading">선택한 동물과의 가상 체험</h2>
            <p>합성 이미지는 가상 체험용입니다. 동물의 실제 크기나 사육 적합성을 판단하는 근거로 사용할 수 없습니다.</p>
            <c:choose>
                <c:when test="${compositeState eq 'READY'}">
                    <p role="status">합성 요청이 접수되어 대기 중입니다.</p>
                </c:when>
                <c:when test="${compositeState eq 'RUNNING'}">
                    <p role="status">사진을 합성하고 있습니다. 다시 요청할 필요가 없습니다.</p>
                </c:when>
                <c:when test="${compositeState eq 'SUCCEEDED'}">
                    <h3>합성 결과</h3>
                    <img src="<c:out value='${compositeImage}'/>" alt="집 사진에 선택한 동물을 합성한 결과" style="max-width: 100%; max-height: 28rem;">
                </c:when>
                <c:when test="${compositeState eq 'FAILED'}">
                    <p role="status">합성에 실패했습니다. 원본 사진과 동물 선택은 유지됩니다. 현재 재시도 기능은 준비 중입니다.</p>
                </c:when>
                <c:otherwise>
                    <p>원본 사진이 준비되었습니다. 현재 AI 합성이 연결되지 않아 합성을 요청할 수 없습니다.</p>
                </c:otherwise>
            </c:choose>
            <c:if test="${compositeState eq 'READY' or compositeState eq 'RUNNING'}">
                <p><a href="<c:url value='/adopt/photo'/>">합성 상태 새로고침</a></p>
            </c:if>
        </section>
    </c:if>

    <c:if test="${photoSkipped}">
        <p>사진과 이미지 합성을 건너뛰었습니다. 사진 없이 양육 계획을 확인할 수 있습니다.</p>
    </c:if>

    <h2><c:choose><c:when test="${not empty photo}">사진 교체</c:when><c:otherwise>사진 입력</c:otherwise></c:choose></h2>
    <p>카메라를 지원하지 않거나 사용할 수 없다면 기기의 사진을 선택해 주세요. 허용 형식 <c:out value="${acceptedTypes}"/>, 최대 <c:out value="${maxBytes}"/>바이트.</p>
    <c:url var="uploadUrl" value="/adopt/photo/upload"/>
    <c:forEach var="mode" items="camera,file">
        <form action="${uploadUrl}" method="post" enctype="multipart/form-data">
            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
            <input type="hidden" name="revision" value="<c:out value='${revision}'/>">
            <c:choose>
                <c:when test="${mode eq 'camera'}">
                    <label for="cameraPhoto">카메라로 촬영</label>
                    <input id="cameraPhoto" name="photo" type="file" accept="<c:out value='${acceptedTypes}'/>" capture="environment" required>
                </c:when>
                <c:otherwise>
                    <label for="devicePhoto">기기에서 사진 선택</label>
                    <input id="devicePhoto" name="photo" type="file" accept="<c:out value='${acceptedTypes}'/>" required>
                </c:otherwise>
            </c:choose>
            <button type="submit">사진 업로드</button>
            <button type="reset">파일 선택 취소</button>
        </form>
    </c:forEach>

    <c:if test="${not photoSkipped}">
        <c:url var="skipUrl" value="/adopt/photo/skip"/>
        <form action="${skipUrl}" method="post">
            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
            <input type="hidden" name="revision" value="<c:out value='${revision}'/>">
            <button type="submit">사진과 이미지 합성 건너뛰기</button>
        </form>
    </c:if>
    <p><c:if test="${not empty photo}">합성을 건너뛰어도 원본 사진은 유지됩니다. </c:if><a class="Button" href="<c:url value='/adopt/care-plan'/>">양육 계획 확인</a></p>
    <p><a href="<c:url value='/adopt/supplies'/>">필수 준비물 및 예상 비용 바로가기</a></p>
</main>

<%@ include file="../common/IncludeBottom.jsp"%>
