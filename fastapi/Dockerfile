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

# 파일 개요: AI 서버(FastAPI) 이미지. 빌드 위치는 저장소 루트(rag-data 포함 목적)
FROM python:3.12-slim
WORKDIR /srv/fastapi
COPY fastapi/requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY fastapi/app app
COPY rag-data /srv/rag-data
USER nobody
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
