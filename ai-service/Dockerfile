# 入库流水线仅使用 Python 标准库，无需 pip 安装第三方依赖
# 经 DaoCloud 公共代理拉取 Docker Hub 官方镜像，与项目内其他基础镜像来源保持一致
FROM docker.m.daocloud.io/library/python:3.12-alpine

ENV PYTHONUNBUFFERED=1 \
    PYTHONDONTWRITEBYTECODE=1 \
    INGEST_HOST=0.0.0.0 \
    INGEST_PORT=8000

WORKDIR /app

# 以非 root 用户运行，最小化容器进程权限
RUN addgroup -S app && adduser -S -G app app

COPY --chown=app:app ingest ./ingest

USER app

EXPOSE 8000

HEALTHCHECK --interval=10s --timeout=5s --start-period=10s --retries=6 \
  CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health')"

CMD ["python", "-m", "ingest.server"]
