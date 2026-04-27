---
name: visualize
description: 基于已有分析产物绘制核心图表
argument-hint: [dataset]
preconditions:
  - data_storage/{dataset}
  - analysis/
outputs:
  - charts/{dataset_stem}_index.md
agents_used: [visualizer]
hil_checkpoints: []
---

# Steps

## Step 1: invoke visualizer

instruction:
  mode: ""
  task_id: visualize_{dataset_stem}
  goal: |
    基于 analysis/ 下与 {dataset} 相关的产物，挑 2-4 张最能表达核心洞察的图，写入 charts/。
  actions:
    - 列出 analysis/ 目录，读所有与 {dataset_stem} 相关的 md / json 产物
    - 从中挑 2-4 个值得图示的发现（分布、对比、趋势、占比、相关等各选一）
    - 用 execute_code 产图：matplotlib 静态图一律 ≥150 DPI，白底
    - 写 `charts/{dataset_stem}_index.md` 作为图注：每张图列"图文件名 / 想表达什么 / 关键数字来源"
  outputs:
    - path: charts/{dataset_stem}_index.md
      shape: |
        # 图注 — {dataset}
        ## <图文件名>
        - 想表达: <一句>
        - 关键数字: <引用 analysis/ 里的具体路径 + 数值>
        ...
  forbidden:
    - 自己重算指标（数字一律从 analysis/ 引用）
    - 出 5 张以上图（信息密度过载）
    - 依赖红绿区分 / 超过三种色相
    - 写入 charts/ 以外的目录

## Step 2: validate outputs

check_exists: true
validate_shape: false

## Step 3: return summary

return: charts/{dataset_stem}_index.md
