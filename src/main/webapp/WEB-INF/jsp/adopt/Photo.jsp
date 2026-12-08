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
<%@ taglib uri="http://java.sun.com/jsp/jstl/functions" prefix="fn"%>
<%@ include file="../common/IncludeTop.jsp"%>

<main id="Catalog" class="adopt-content final-adopt" lang="ko">
    <header class="shop-heading"><h1>함께할 공간 등록</h1><p>집 사진에 선택한 동물을 합성해 볼 수 있습니다. 건너뛰어도 됩니다.</p></header>
    <%@ include file="../catalog/IncludeBreedNames.jspf"%>
    <p>선택한 동물 · <c:out value="${empty breedNames[animalId] ? animalName : breedNames[animalId]}"/></p>
    <p><a href="<c:url value='/adopt/recommendations'/>">동물 선택으로 돌아가기</a></p>
    <p class="muted">사진은 접속 중에만 임시 보관하며, 동의한 경우에만 외부 AI로 전송합니다.</p>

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
            <button type="submit" class="secondary">저장된 사진 삭제</button>
        </form>
        <section aria-labelledby="compositeHeading">
            <h2 id="compositeHeading">가상 체험</h2>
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
                    <p class="muted">가상 이미지이며 실제 크기나 사육 적합성 판단에 쓸 수 없습니다.</p>
                </c:when>
                <c:when test="${compositeState eq 'FAILED'}">
                    <p role="status">합성에 실패했습니다. 원본 사진과 동물 선택은 유지됩니다. 아래 버튼으로 다시 시도할 수 있습니다.</p>
                </c:when>
            </c:choose>
            <c:if test="${canCompose and (empty compositeState or compositeState eq 'FAILED')}">
                <c:url var="composeUrl" value="/adopt/photo/compose"/>
                <c:choose>
                    <c:when test="${photoConsented}">
                        <form action="${composeUrl}" method="post" onsubmit="var b=this.querySelector('button[type=submit]'); if(b.disabled){return false;} b.disabled=true;">
                            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                            <input type="hidden" name="revision" value="<c:out value='${revision}'/>">
                                <input type="hidden" name="failedJobId" value="<c:out value='${failedJobId}'/>">
                            <button type="submit"><c:choose><c:when test="${compositeState eq 'FAILED'}">합성 다시 시도</c:when><c:otherwise>합성 요청</c:otherwise></c:choose></button>
                        </form>
                    </c:when>
                    <c:otherwise>
                        <button type="button" id="openConsent">합성 요청</button>
                        <dialog id="consentDialog" aria-labelledby="consentTitle">
                            <form action="${composeUrl}" method="post" onsubmit="var b=this.querySelector('button[type=submit]'); if(b.disabled){return false;} b.disabled=true;">
                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                                <input type="hidden" name="revision" value="<c:out value='${revision}'/>">
                                <input type="hidden" name="failedJobId" value="<c:out value='${failedJobId}'/>">
                                <h3 id="consentTitle">사진 외부 전송 동의</h3>
                                <%@ include file="IncludePhotoPrivacy.jspf"%>
                                <ul>
                                    <li>AI 서버를 거쳐 외부 AI 이미지 서비스로 전송되며, 이후 보관·처리는 해당 서비스 정책을 따릅니다.</li>
                                    <li>이 서비스는 사진을 데이터베이스에 저장하지 않고 접속 중에만 보관합니다.</li>
                                </ul>
                                <label><input type="checkbox" name="consent" value="true" required> <span class="badge">필수</span> 사진 전송에 동의합니다.</label>
                                <div class="button-row button-row--end">
                                    <button type="button" id="closeConsent" class="secondary">취소</button>
                                    <button type="submit">동의하고 합성 요청</button>
                                </div>
                            </form>
                        </dialog>
                        <script>
                            (function () {
                                var dialog = document.getElementById('consentDialog');
                                document.getElementById('openConsent').addEventListener('click', function () { dialog.showModal(); });
                                document.getElementById('closeConsent').addEventListener('click', function () { dialog.close(); });
                            })();
                        </script>
                    </c:otherwise>
                </c:choose>
            </c:if>
            <c:if test="${compositeState eq 'READY' or compositeState eq 'RUNNING'}">
                <p><a href="<c:url value='/adopt/photo'/>">합성 상태 새로고침</a></p>
            </c:if>
        </section>
    </c:if>

    <c:if test="${photoSkipped}">
        <p>사진과 이미지 합성을 건너뛰었습니다. 사진 없이 양육 계획을 확인할 수 있습니다.</p>
    </c:if>

    <details class="upload-area" ${empty photo ? 'open' : ''}>
    <summary><c:choose><c:when test="${not empty photo}">사진 바꾸기</c:when><c:otherwise>사진 올리기</c:otherwise></c:choose></summary>
    <%@ include file="IncludePhotoPrivacy.jspf"%>
    <p class="muted">허용 형식 <c:out value="${fn:toUpperCase(fn:replace(fn:replace(acceptedTypes, 'image/', ''), ',', ', '))}"/>, 최대 <fmt:formatNumber value="${maxBytes / 1048576}" maxFractionDigits="1"/>MB.</p>
    <c:url var="uploadUrl" value="/adopt/photo/upload"/>
    <div class="card-grid card-grid--2">
    <c:forEach var="mode" items="camera,file">
        <form class="upload-card" action="${uploadUrl}" method="post" enctype="multipart/form-data">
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
            <div class="button-row">
                <button type="submit" class="${mode eq 'camera' or not empty photo ? 'secondary' : ''}">사진 업로드</button>
                <button type="reset" class="secondary">파일 선택 취소</button>
            </div>
        </form>
    </c:forEach>
    </div>
    </details>

    <c:if test="${not photoSkipped and compositeState ne 'SUCCEEDED'}">
        <c:url var="skipUrl" value="/adopt/photo/skip"/>
        <form action="${skipUrl}" method="post">
            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
            <input type="hidden" name="revision" value="<c:out value='${revision}'/>">
            <button type="submit" class="secondary">사진과 이미지 합성 건너뛰기</button>
        </form>
    </c:if>
    <c:if test="${not empty photo and compositeState ne 'SUCCEEDED'}"><p class="muted">합성을 건너뛰어도 원본 사진은 유지됩니다.</p></c:if>
    <p><a class="Button ${not empty photo and canCompose and compositeState ne 'SUCCEEDED' ? 'secondary' : ''}" href="<c:url value='/adopt/care-plan'/>">양육 계획 확인</a></p>
    <p><a href="<c:url value='/adopt/supplies'/>">필수 준비물 및 예상 비용 바로가기</a></p>
</main>

<%@ include file="../common/IncludeBottom.jsp"%>
