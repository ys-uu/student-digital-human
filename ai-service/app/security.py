# -*- coding: utf-8 -*-
"""鉴权：本地验签 JWT + 查 Redis 黑名单（规范 17.7）。

要点：
- 不请求 Java 做鉴权，本地用同一密钥 HS256 验签，避免每次对话多一跳；
- 必须校验 tokenType=access，refresh token 不能用来调接口；
- 必须查黑名单，否则用户退出登录后旧 token 仍可继续烧 token 配额。
"""
from __future__ import annotations

import logging
from dataclasses import dataclass

import jwt
from fastapi import Header, HTTPException
from redis import Redis

from .config import settings

log = logging.getLogger(__name__)

_redis: Redis | None = None


def redis_client() -> Redis:
    """惰性创建 Redis 连接（全局复用，避免每次请求建连）。"""
    global _redis
    if _redis is None:
        _redis = Redis(
            host=settings.REDIS_HOST,
            port=settings.REDIS_PORT,
            db=settings.REDIS_DB,
            password=settings.REDIS_PASSWORD or None,
            decode_responses=True,
            socket_connect_timeout=3,
            socket_timeout=3,
        )
    return _redis


@dataclass(frozen=True)
class CurrentUser:
    user_id: str      # 统一用字符串，避免 JS 大整数精度丢失
    role: int
    token: str


def current_user(authorization: str | None = Header(default=None)) -> CurrentUser:
    """解析并校验 Authorization: Bearer {access_token}。"""
    if not authorization or not authorization.lower().startswith("bearer "):
        raise HTTPException(status_code=401, detail="未登录")

    token = authorization[7:].strip()

    try:
        claims = jwt.decode(
            token,
            settings.JWT_SECRET,
            algorithms=[settings.JWT_ALGORITHM],
            options={"verify_exp": True},
        )
    except jwt.ExpiredSignatureError:
        log.warning("AI 鉴权失败：token 已过期")
        raise HTTPException(status_code=401, detail="登录已过期，请重新登录") from None
    except jwt.InvalidTokenError as exc:
        # 最常见原因：JWT_SECRET 与 Java 不一致
        log.warning("AI 鉴权失败：token 校验不通过 reason=%s", type(exc).__name__)
        raise HTTPException(status_code=401, detail="Token 无效") from None

    if claims.get("tokenType") != "access":
        log.warning("AI 鉴权失败：token 类型错误 type=%s", claims.get("tokenType"))
        raise HTTPException(status_code=401, detail="Token 类型错误")

    user_id = claims.get("userId")
    if user_id is None:
        raise HTTPException(status_code=401, detail="Token 缺少用户标识")

    # 黑名单：key 与 backend/common/RedisKeys.java:16 完全一致
    try:
        if redis_client().exists(settings.BLACKLIST_KEY_TEMPLATE.format(token=token)):
            log.warning("AI 鉴权失败：token 已在黑名单（用户已退出登录） userId=%s", user_id)
            raise HTTPException(status_code=401, detail="登录已失效，请重新登录")
    except HTTPException:
        raise
    except Exception as exc:  # noqa: BLE001
        # Redis 不可用时是「降级」而不是「放行」：宁可让本次请求失败，也不能让已注销的 token 生效
        log.error("Redis 黑名单校验失败，拒绝本次请求 userId=%s", user_id, exc_info=exc)
        raise HTTPException(status_code=503, detail="鉴权服务暂不可用") from None

    return CurrentUser(user_id=str(user_id), role=int(claims.get("role") or 0), token=token)