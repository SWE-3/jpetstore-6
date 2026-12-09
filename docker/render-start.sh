#!/bin/bash
#
#    Copyright 2010-2026 the original author or authors.
#
#    Licensed under the Apache License, Version 2.0 (the "License");
#    you may not use this file except in compliance with the License.
#    You may obtain a copy of the License at
#
#       https://www.apache.org/licenses/LICENSE-2.0
#
#    Unless required by applicable law or agreed to in writing, software
#    distributed under the License is distributed on an "AS IS" BASIS,
#    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
#    See the License for the specific language governing permissions and
#    limitations under the License.
#
# 파일 개요: Render 단일 컨테이너 시작(AI 서버 → 웹 서버 → 암호 문지기). 바깥에는 문지기 포트만 노출
set -e
: "${GATE_PASSWORD:?GATE_PASSWORD(접속 암호)를 환경변수로 지정해야 합니다}"
: "${JPETSTORE_DB_URL:?JPETSTORE_DB_URL이 필요합니다}"

export JPETSTORE_AI_BASE_URL=http://127.0.0.1:8000
export JPETSTORE_AI_CONNECT_TIMEOUT_MS=${JPETSTORE_AI_CONNECT_TIMEOUT_MS:-3000}
export JPETSTORE_AI_READ_TIMEOUT_MS=${JPETSTORE_AI_READ_TIMEOUT_MS:-90000}
export JPETSTORE_AI_MAX_RESPONSE_BYTES=${JPETSTORE_AI_MAX_RESPONSE_BYTES:-8388608}
export AI_SERVICE_MODE=${AI_SERVICE_MODE:-llm}
export OPENAI_IMAGE_MODEL=${OPENAI_IMAGE_MODEL:-gpt-image-2}

(cd /srv/fastapi && /srv/venv/bin/uvicorn app.main:app --host 127.0.0.1 --port 8000) &
# 무료 메모리(512MB) 한도 안에서 실행하도록 힙과 GC 제한
export CATALINA_OPTS="-Xmx256m -Xss512k -XX:+UseSerialGC -XX:MaxMetaspaceSize=128m"
"$CATALINA_HOME/bin/catalina.sh" run &
exec /srv/venv/bin/python /srv/gate.py
