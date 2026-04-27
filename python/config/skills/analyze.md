---
name: analyze
description: 探索性数据分析：找模式、挖洞察
argument-hint: [dataset, analysis_type]
preconditions:
  - data_storage/{dataset}
outputs:
  - analysis/explore_{dataset_stem}_{analysis_type}.md
  - analysis/explore_{dataset_stem}_{analysis_type}_metrics.json
agents_used: [analyst]
hil_checkpoints: []
---

# Steps

## Step 1: invoke analyst

instruction:
  mode: explore
  task_id: explore_{dataset_stem}_{analysis_type}
  goal: |
    对 data_storage/{dataset} 做 "{analysis_type}" 方向的探索分析，产出 3-5 条可被报告引用的定量发现。
  actions:
    - 列出工作目录，确认 data_storage/{dataset} 存在
    - 用 execute_code 把数据读成 DataFrame；**第一件事 print(df.columns.tolist()) 与 df.shape**
    - 只基于上一条 print 出来的真实列名，围绕 "{analysis_type}" 方向做 3-5 个聚合 / 分布 / 趋势 / 相关性分析
    - 每个发现都量化（均值、占比、倍率、相关系数等），**用 execute_code 把对应数字 print 出来**
    - 把 print 过的数字原样写进 metrics.json（便于报告阶段直接引用）
  outputs:
    - path: analysis/explore_{dataset_stem}_{analysis_type}.md
      shape: |
        # 探索分析 — {dataset}（方向：{analysis_type}）
        ## 关键发现
        1. <一句话结论> —— 证据：<数字 + 列名>
        2. <...>
        3. <...>
        ## 后续可追的线索
        - <为 hypothesis 阶段准备的方向>
    - path: analysis/explore_{dataset_stem}_{analysis_type}_metrics.json
      shape: |
        {
          "findings": [
            {"id": "f1", "claim": "<...>", "metric": <number>, "unit": "<...>", "columns": ["<col1>"]}
          ]
        }
  forbidden:
    - 产出文件里出现任何 execute_code 的 stdout 中没显示过的列名或数值
    - 打质量评分（那是 quality 模式的事）
    - 写 H0 / H1 假设（那是 hypothesis 模式的事）
    - 画图、写复现脚本
    - 写入 analysis/ 以外的目录

## Step 2: validate outputs

check_exists: true
validate_shape: true

## Step 3: return summary

return: analysis/explore_{dataset_stem}_{analysis_type}.md
