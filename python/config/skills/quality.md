---
name: quality
description: 数据质量检查：打分 + 问题清单
argument-hint: [dataset]
preconditions:
  - data_storage/{dataset}
outputs:
  - analysis/quality_{dataset_stem}_report.md
  - analysis/quality_{dataset_stem}_score.json
agents_used: [analyst]
hil_checkpoints: []
---

# Steps

## Step 1: invoke analyst

instruction:
  mode: quality
  task_id: quality_{dataset_stem}
  goal: |
    评估 data_storage/{dataset} 的质量，产出 0-100 的可用性评分与问题清单。
  actions:
    - 列出工作目录，确认 data_storage/{dataset} 存在
    - 用 execute_code 读 CSV 为 DataFrame；**第一件事 print(df.columns.tolist()) 与 df.shape**
    - 计算每列缺失率（NaN + 空串），**print 结果表**
    - 检测重复行数和占比，**print 具体数字**
    - 对数值列做 3σ 异常值检测，**print 每列的异常点数量**
    - 核对日期列能否被 pandas 解析，**print 解析失败数量**
    - 基于以上 stdout 里出现过的真实数字给出三个维度分（完整性 / 唯一性 / 一致性）并合成总分
  outputs:
    - path: analysis/quality_{dataset_stem}_report.md
      shape: |
        # 质量报告 — {dataset}
        ## 总评分 (0-100)
        <整数>
        ## 各维度评分
        - 完整性: <0-100> —— <一句依据>
        - 唯一性: <0-100> —— <一句依据>
        - 一致性: <0-100> —— <一句依据>
        ## 问题清单
        - <逐条列举，每条指明列名与量化证据>
    - path: analysis/quality_{dataset_stem}_score.json
      shape: |
        {
          "total": <int>,
          "dimensions": {
            "completeness": <int>,
            "uniqueness": <int>,
            "consistency": <int>
          }
        }
  forbidden:
    - 产出文件里出现任何 execute_code 的 stdout 中没显示过的字段名或数值（宁可空也不虚构）
    - 做描述性统计之外的关联分析（那是 explore 模式的事）
    - 产出任何假设（那是 hypothesis 模式的事）
    - 画图、写复现脚本
    - 写入 analysis/ 以外的目录

## Step 2: validate outputs

check_exists: true
validate_shape: true

## Step 3: return summary

return: analysis/quality_{dataset_stem}_report.md
