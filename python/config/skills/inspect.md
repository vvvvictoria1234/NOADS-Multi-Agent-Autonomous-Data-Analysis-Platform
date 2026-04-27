---
name: inspect
description: 快速看一眼数据（schema + 头几行），不做分析
argument-hint: [dataset]
preconditions:
  - data_storage/{dataset}
outputs:
  - analysis/inspect_{dataset_stem}.md
agents_used: [analyst]
hil_checkpoints: []
---

# Steps

## Step 1: invoke analyst

instruction:
  mode: inspect
  task_id: inspect_{dataset_stem}
  goal: |
    给 data_storage/{dataset} 一份初检速览，让后续分析有底。不做统计、不下结论。
  actions:
    - 列出工作目录，确认 data_storage/{dataset} 存在
    - 用 execute_code 读 CSV 为 DataFrame；**print(df.columns.tolist())、df.dtypes、df.shape、df.head(5)**
    - 用 print 出来的结果（不是猜测）填入速览表格
  outputs:
    - path: analysis/inspect_{dataset_stem}.md
      shape: |
        # 数据速览 — {dataset}
        ## 基本信息
        - 行数: <n>
        - 列数: <n>
        - 文件大小: <值+单位>
        ## 字段清单
        | 列名 | 推断类型 | 备注 |
        |---|---|---|
        ...
        ## 前 5 行样例
        <表格或代码块>
  forbidden:
    - 产出文件里出现任何 execute_code 的 stdout 中没显示过的列名或数字
    - 做任何统计分析或关联计算
    - 给评分、列问题清单（那是 quality 模式的事）
    - 写入 analysis/ 以外的目录

## Step 2: validate outputs

check_exists: true
validate_shape: true

## Step 3: return summary

return: analysis/inspect_{dataset_stem}.md
