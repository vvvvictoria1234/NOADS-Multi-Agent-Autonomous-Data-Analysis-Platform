---
name: hypothesis
description: 假设生成：H0/H1 + 可证伪性 + 验证路径
argument-hint: [dataset, domain]
preconditions:
  - data_storage/{dataset}
outputs:
  - analysis/hypothesis_{dataset_stem}_{domain}.md
  - analysis/hypothesis_{dataset_stem}_{domain}.json
agents_used: [analyst]
hil_checkpoints: []
---

# Steps

## Step 1: invoke analyst

instruction:
  mode: hypothesis
  task_id: hypothesis_{dataset_stem}_{domain}
  goal: |
    围绕 {domain} 领域，基于 data_storage/{dataset} 与 analysis/ 下已有产物，生成 3-5 条可证伪的假设。
  actions:
    - 列出 analysis/ 目录，把该数据集现有的 explore / quality 产物都读一遍
    - 用 execute_code 读原始数据；**第一件事 print(df.columns.tolist()) 与 df.shape**
    - 只基于 print 出来的真实列名，围绕 {domain} 生成 3-5 条可证伪假设
    - 每条假设必须给出 H0、H1、观测指标（引用真实列名）、验证路径、优先级
    - 验证路径必须能用现有列算出来；写不出验证路径的假设直接丢弃
    - JSON 和 Markdown 两份产出内容一致（MD 给人读，JSON 给下游程序读）
  outputs:
    - path: analysis/hypothesis_{dataset_stem}_{domain}.md
      shape: |
        # 假设清单 — {dataset}（领域：{domain}）
        ## H1
        - H0: <...>
        - H1: <...>
        - 观测指标: <列名 + 计算方式>
        - 验证路径: <分步>
        - 优先级: P0 | P1 | P2
        ## H2
        <...>
    - path: analysis/hypothesis_{dataset_stem}_{domain}.json
      shape: |
        {
          "hypotheses": [
            {
              "id": "H1",
              "h0": "<...>",
              "h1": "<...>",
              "metric": "<列名 + 计算方式>",
              "verification": "<步骤>",
              "priority": "P0"
            }
          ]
        }
  forbidden:
    - 产出文件里出现任何 execute_code 的 stdout 或 analysis/ 已有产物里没出现过的列名
    - 下定性结论（要的是可证伪假设，不是定论）
    - 给没有可观测指标的"猜想"
    - 做描述统计（那是 explore 模式的事）
    - 打质量分（那是 quality 模式的事）
    - 写入 analysis/ 以外的目录

## Step 2: validate outputs

check_exists: true
validate_shape: true

## Step 3: return summary

return: analysis/hypothesis_{dataset_stem}_{domain}.md
