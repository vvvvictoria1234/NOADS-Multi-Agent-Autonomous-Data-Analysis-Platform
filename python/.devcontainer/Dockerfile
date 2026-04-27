# NOADS dev container — Python 3.11 + CJK fonts + UTF-8 everywhere.
# 与 Phase 2 部署目标镜像一致：开发就是部署。
FROM python:3.11-slim

# 系统依赖：
#   - fonts-noto-cjk*     matplotlib 中文字体（M3 自动注入的字体名里就有 Noto）
#   - libgomp1            numpy / scipy 的 OpenMP 运行时
#   - git curl ca-certs   日常工具
#   - locales             生成 C.UTF-8 / en_US.UTF-8
RUN apt-get update && apt-get install -y --no-install-recommends \
        fonts-noto-cjk fonts-noto-cjk-extra \
        libgomp1 \
        git curl ca-certificates \
        locales \
 && sed -i 's/# *\(en_US.UTF-8\)/\1/' /etc/locale.gen && locale-gen \
 && rm -rf /var/lib/apt/lists/*

# 全栈 UTF-8。第一期踩了 5+ 个 GBK 坑，这里一次封死。
ENV LANG=C.UTF-8 \
    LC_ALL=C.UTF-8 \
    PYTHONIOENCODING=utf-8 \
    PYTHONUNBUFFERED=1 \
    PIP_DISABLE_PIP_VERSION_CHECK=1

WORKDIR /workspace
