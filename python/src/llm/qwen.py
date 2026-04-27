import os
from typing import Any, Type

from langchain_openai import ChatOpenAI

from .base import BaseProvider


def _build_qwen(**kwargs: Any) -> ChatOpenAI:
    kwargs.setdefault(
        "base_url",
        os.getenv(
            "DASHSCOPE_BASE_URL",
            "https://dashscope.aliyuncs.com/compatible-mode/v1",
        ),
    )
    kwargs.setdefault("api_key", os.getenv("DASHSCOPE_API_KEY"))
    return ChatOpenAI(**kwargs)


class QwenProvider(BaseProvider):
    """Provider for Alibaba Qwen models via DashScope's OpenAI-compatible API."""

    def get_model_class(self) -> Type:
        return _build_qwen
