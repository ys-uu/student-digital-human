# =====================================================================
# ai-service（SSE 流式答疑）容器镜像
# 与 Dockerfile（入库流水线）共用同一构建上下文，靠 docker-compose 的
#   build.args.ROLE / command 区分：默认跑入库，传 ROLE=sse 跑答疑服务。
# =====================================================================
FROM docker.m.daocloud.io/library/python:3.12-alpine

ARG ROLE=ingest
ENV PYTHONUNBUFFERED=1 \
    PYTHONDONTWRITEBYTECODE=1 \
    PIP_NO_CACHE_DIR=1 \
    PIP_DISABLE_PIP_VERSION_CHECK=1 \
    ROLE=${ROLE} \
    INGEST_HOST=0.0.0.0 \
    INGEST_PORT=8000

WORKDIR /app

RUN addgroup -S app && adduser -S -G app app

# 答疑服务需要第三方依赖；入库流水线只用标准库，装不装都无副作用
COPY requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt

COPY --chown=app:app ingest ./ingest
COPY --chown=app:app app ./app

USER app

EXPOSE 8000

# 答疑服务暴露 /healthz，入库服务暴露 /health；ROLE 区分探测地址
HEALTHCHECK --interval=10s --timeout=5s --start-period=20s --retries=6 \
  CMD python -c "import os,urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/healthz' if os.getenv('ROLE')=='sse' else 'http://127.0.0.1:8000/health')"

# 默认行为保持与旧 Dockerfile 完全一致：跑入库流水线
# 答疑服务由 docker-compose 覆盖 command 为 uvicorn
CMD ["python", "-m", "ingest.server"]