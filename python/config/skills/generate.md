---
name: generate
description: 生成可独立运行的复现脚本
argument-hint: [dataset]
preconditions:
  - data_storage/{dataset}
  - analysis/
outputs:
  - code/{dataset_stem}_reproduce.py
agents_used: [coder]
hil_checkpoints: []
---

# Steps

## Step 1: invoke coder

instruction:
  mode: ""
  task_id: generate_{dataset_stem}
  goal: |
    把 analysis/ 和 charts/ 下与 {dataset} 相关的已有结论，固化为可独立运行的 Python 脚本。
  actions:
    - 列出 analysis/ 与 charts/ 目录，读所有与 {dataset_stem} 相关的产物
    - 提炼"值得复现的指标与图"清单
    - 写一个自包含脚本：参数化输入路径、读取 CSV、清洗、计算关键指标、产图或打印结果
    - 脚本顶部三行中文注释：输入 / 输出 / 复现哪些文件
    - 用 execute_code 对关键片段跑一次小样本，确保可执行
  outputs:
    - path: code/{dataset_stem}_reproduce.py
      shape: |
        # 输入: data_storage/{dataset}
        # 输出: <脚本输出目标>
        # 复现: <指向 analysis/ 和 charts/ 的具体文件>

        import argparse
        import pandas as pd
        ...

        if __name__ == "__main__":
            ...
  forbidden:
    - 在脚本里做新分析（只复现已有结论）
    - 发网络请求 / 调付费 API
    - 写入 code/ 以外的目录

## Step 2: validate outputs

check_exists: true
validate_shape: false

## Step 3: return summary

return: code/{dataset_stem}_reproduce.py
