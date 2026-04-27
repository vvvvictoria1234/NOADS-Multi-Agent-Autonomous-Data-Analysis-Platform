---
name: do-all
description: 编排型：串联 quality → analyze → hypothesis → visualize → generate → report
argument-hint: [dataset, focus, format]
preconditions:
  - data_storage/{dataset}
outputs:
  - reports/{dataset_stem}_report.md
agents_used: []
hil_checkpoints: [after_quality, after_hypothesis]
---

# Steps

## Step 1: invoke skill quality

with:
  dataset: "{dataset}"

## Step 2: hil_checkpoint

prompt: "数据质量报告已完成。是否继续探索分析？"
on_reject: abort

## Step 3: invoke skill analyze

with:
  dataset: "{dataset}"
  analysis_type: "{focus}"

## Step 4: invoke skill hypothesis

with:
  dataset: "{dataset}"
  domain: "{focus}"

## Step 5: hil_checkpoint

prompt: "假设清单已完成。方向是否确认？"
on_reject: loop_to_step 4

## Step 6: invoke skill visualize

with:
  dataset: "{dataset}"

## Step 7: invoke skill generate

with:
  dataset: "{dataset}"

## Step 8: invoke skill report

with:
  dataset: "{dataset}"
  format: "{format}"
