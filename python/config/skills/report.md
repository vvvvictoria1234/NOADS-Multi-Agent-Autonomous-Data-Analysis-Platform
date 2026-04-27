---
name: report
description: 综合报告撰写
argument-hint: [dataset, format]
preconditions:
  - analysis/
outputs:
  - reports/{dataset_stem}_report.md
agents_used: [writer]
hil_checkpoints: []
---

# Steps

## Step 1: invoke writer

instruction:
  mode: ""
  task_id: report_{dataset_stem}
  goal: |
    把 analysis/、charts/、code/ 下与 {dataset} 相关的产物整合为一份综合 {format} 报告，写入 reports/。
  actions:
    - 第一步必做：调用 list_directory 分别列出 `analysis/`、`charts/`、`code/` 三个目录，记下真实存在的文件名
    - 只读取 step 1 列出来的真实文件；任何没在 list_directory 输出里出现过的文件名一律不准引用
    - 按"摘要 → 数据来源 → 关键发现 → 风险与不确定性 → 行动建议"组织
    - 每条数字结论回指具体证据文件的路径
    - 图以相对路径嵌入（从 charts/）
    - 代码片段不超过 10 行；更多让读者自己去 code/ 查
    - 最后必做：调用 write_document 工具把整份 Markdown 写入 reports/{dataset_stem}_report.md（光在 chat 回复里贴出来不算交付，必须落盘）
  outputs:
    - path: reports/{dataset_stem}_report.md
      shape: |
        # {dataset} 分析报告
        ## 摘要
        <3-5 句>
        ## 数据来源
        ## 关键发现
        ## 风险与不确定性
        ## 行动建议
  forbidden:
    - 把报告内容仅作为 chat 最终回复返回而不调用 write_document（那样文件不存在，skill 会判 TASK_INCOMPLETE）
    - 引用任何没出现在 list_directory 输出里的文件名（宁可 TASK_INCOMPLETE 也不要编路径）
    - 自己重算任何指标（数字一律从 analysis/ 引用）
    - 自己画图（图一律从 charts/ 引用）
    - 代码片段超过 10 行
    - 写入 reports/ 以外的目录

## Step 2: validate outputs

check_exists: true
validate_shape: false

## Step 3: return summary

return: reports/{dataset_stem}_report.md
