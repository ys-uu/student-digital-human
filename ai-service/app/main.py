# -*- coding: utf-8 -*-
"""ai-service 入口（FastAPI）。

启动：
    uvicorn app.main:app --host 0.0.0.0 --port 8000
经 Nginx 访问：/api/v1/ai/** → ai-service:8000（见 nginx/nginx.conf:88）
"""
from __future__ import annotations

import logging

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from .config import settings
from .routers import chat_stream

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s %(levelname)-5s [%(name)s] %(message)s",
)
log = logging.getLogger(__name__)

app = FastAPI(title=settings.APP_NAME, version="0.1.0")

# 开发期直连 8000 时允许前端跨域；生产走 Nginx 同源，不会触发
app.add_middleware(
    CORSMiddleware,
    allow_origins=["http://localhost:5173", "http://localhost:5174"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

app.include_router(chat_stream.router)


@app.get("/healthz")
def healthz():
    """容器健康检查（不触达外部依赖，避免把上游故障算成本服务不健康）。"""
    return {"status": "ok", "model": settings.LLM_MODEL}


@app.on_event("startup")
def on_startup():
    log.info(
        "%s 启动：model=%s java=%s redis=%s:%s",
        settings.APP_NAME, settings.LLM_MODEL,
        settings.JAVA_BASE_URL, settings.REDIS_HOST, settings.REDIS_PORT,
    )